// Team Ping relay: forwards marker updates between clients in the same room. Stores nothing on disk.
import { createServer } from 'node:http';
import { WebSocketServer, WebSocket } from 'ws';

const PORT = Number(process.env.PORT || 8080);
const MAX_CLIENTS = 500;
const MAX_ROOM = 32;
const MAX_PER_SECOND = 40;
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/;
const ROOM = /^[0-9a-f]{64}$/;

const rooms = new Map(); // room -> Map<player uuid, socket>

const http = createServer((req, res) => res.end('Team Ping relay is running\n'));
const wss = new WebSocketServer({ server: http, maxPayload: 1024 });

function broadcast(ws, message) {
  const text = JSON.stringify(message);
  for (const peer of rooms.get(ws.room)?.values() ?? []) {
    // Skip slow peers rather than queueing stale positions for them.
    if (peer !== ws && peer.readyState === WebSocket.OPEN && peer.bufferedAmount < 65536) peer.send(text);
  }
}

function leave(ws) {
  const members = rooms.get(ws.room);
  if (!members || members.get(ws.id) !== ws) return;
  broadcast(ws, { type: 'off', id: ws.id });
  members.delete(ws.id);
  if (members.size === 0) rooms.delete(ws.room);
}

const int = (v, max) => Number.isInteger(v) && v >= 0 && v <= max;
const coord = v => Number.isFinite(v) && Math.abs(v) <= 3.2e7;

function handle(ws, m) {
  if (!ws.room) {
    if (m.type !== 'join' || m.v !== 1 || !ROOM.test(m.room) || !UUID.test(m.id)) return ws.close(1008, 'bad join');
    const members = rooms.get(m.room) ?? new Map();
    const previous = members.get(m.id); // same player reconnecting
    if (!previous && members.size >= MAX_ROOM) return ws.close(1013, 'room full');
    previous?.terminate();
    ws.room = m.room;
    ws.id = m.id;
    members.set(m.id, ws);
    rooms.set(m.room, members);
  } else if (m.type === 'off') {
    broadcast(ws, { type: 'off', id: ws.id });
  } else if (m.type === 'pos') {
    if (!(int(m.t, Number.MAX_SAFE_INTEGER) && typeof m.dim === 'string' && m.dim.length <= 128
        && coord(m.x) && coord(m.y) && coord(m.z) && int(m.color, 0xffffff)
        && int(m.pearls, 9999) && int(m.gaps, 9999) && int(m.notches, 9999))) return;
    const { t, dim, x, y, z, color, pearls, gaps, notches } = m;
    broadcast(ws, { type: 'pos', id: ws.id, t, dim, x, y, z, color, pearls, gaps, notches });
  }
}

wss.on('connection', ws => {
  if (wss.clients.size > MAX_CLIENTS) return ws.close(1013, 'relay full');
  ws.alive = true;
  let windowStart = Date.now();
  let count = 0;
  const joinTimer = setTimeout(() => { if (!ws.room) ws.terminate(); }, 10000);

  ws.on('pong', () => { ws.alive = true; });
  ws.on('error', () => ws.terminate());
  ws.on('close', () => { clearTimeout(joinTimer); leave(ws); });
  ws.on('message', data => {
    const now = Date.now();
    if (now - windowStart >= 1000) { windowStart = now; count = 0; }
    if (++count > MAX_PER_SECOND) return;
    let message;
    try { message = JSON.parse(data.toString()); } catch { return ws.close(1007, 'bad json'); }
    if (message && typeof message === 'object') handle(ws, message);
  });
});

// Drop dead connections and keep hosting proxies from closing idle ones.
setInterval(() => {
  for (const ws of wss.clients) {
    if (!ws.alive) { ws.terminate(); continue; }
    ws.alive = false;
    ws.ping();
  }
}, 30000);

http.listen(PORT, () => console.log(`Team Ping relay listening on port ${PORT}`));
