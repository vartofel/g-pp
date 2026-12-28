# Team Ping (Fabric, Minecraft 1.21.11)

A tiny through-wall marker above your head, visible to teammates on the same channel,
showing your ender pearls, golden apples and enchanted golden apples.

## Setup
1. **Host the relay** (`relay/` folder, Node 20+): `npm install && npm start`. It listens on `$PORT`
   (default 8080). On a Node hosting service, set the root directory to `relay`, build with
   `npm install` and start with `npm start`. The host must support WebSockets.
2. **Install the mod** on every player's client (Fabric Loader + Fabric API; Mod Menu optional).
   Nothing is installed on the Minecraft server. Remove the 1.0.0 jar, also from the server.
3. In the mod settings (or `config/teamping.json`), set the same relay address on every client,
   for example `wss://your-relay.example.com`. For a local test use `ws://localhost:8080`.

## Use
Press **G** to toggle your marker. Teammates must use the same Minecraft server address,
channel and team key.

## Privacy
While your marker is on, your coordinates, dimension, item counts and player UUID go through the relay.
Use `wss://` over the internet. The channel alone is not a password: set a **team key**, or anyone who
knows your server address and channel could listen in. The relay does not verify player identity.

Check your server's rules: many servers ban mods that share positions.

## Build
Push to GitHub, open **Actions > build**, download the `teamping-jar` artifact.
Locally: `gradle build` with JDK 21 and Gradle 9.2.1.
