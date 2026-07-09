# Project & Implementation Report: Neon Snake Game

This report provides a detailed overview of the **Neon Snake Game** project, its underlying architecture, the newly implemented terminal QR code compiler, and the companion mobile-friendly HTML5 web version.

---

## 🎮 About the Project

**Neon Snake** is a premium, retro-cyber arcade game inspired by the classic Snake. It features modern gaming enhancements:
- **Visuals**: Dynamic glow rendering, grid outlines, rounded tiles, and active particle explosions upon eating items or colliding.
- **Obstacles**: Randomly placed barriers depending on the selected difficulty level.
- **Power-Ups**: 
  - **Speed (⚡)**: Accelerates snake movement by 28% for 6.5 seconds.
  - **Shield (🛡️)**: Charges a buffer that protects the snake from one collision (walls, body, or obstacles).
  - **Bonus (+)**: Awards three extra points to the score.
- **Leaderboards**: Persistent saving of the top 8 local high scores.
- **Audio Synthesizer**: Custom, retro-style sound effect generation and a looping background melody synthesized in real-time.

---

## 🏛️ Core Architecture

The project consists of two parallel implementations: a **Desktop Java Swing application** and a **responsive HTML5 Web application**, bridged by a **Node.js build & server script**.

```
Snakegame/
├── run.js                 <-- Compilation, Packaging, and Local QR Web Server
├── package.json           <-- Node dependency descriptor (qrcode-terminal)
├── SnakeGame.jar          <-- Standalone executable compiled for PC desktop
├── src/                   <-- Original Desktop Java codebase
│   ├── App.java
│   └── SnakeGame.java
└── web/                   <-- Portable Web client (HTML5/CSS3/JS)
    ├── index.html
    ├── style.css
    └── app.js
```

### 1. The Desktop Application (Java Swing)
The game was originally built for desktop computers using the standard Java Swing and AWT frameworks:
- **Main Entry ([App.java](file:///d:/Snakgame/Snakegame/src/App.java))**: Creates the window (`JFrame`), initializes the canvas panel, and starts the game loop.
- **Game Engine ([SnakeGame.java](file:///d:/Snakgame/Snakegame/src/SnakeGame.java))**: Handles the core mechanics, game state updates, obstacle calculation, particle physics, key inputs, and synthesizes 16-bit sound loops using Java `AudioSystem` PCM buffers.

### 2. The Web Application (HTML5 / Web Audio API)
To allow players to scan a terminal QR code and play immediately on mobile phones, tablets, or other PCs, a client-side clone was built from scratch:
- **HTML Layout ([index.html](file:///d:/Snakgame/Snakegame/web/index.html))**: Structure for HUD scores, Main Menu, Settings, Leaderboards, Canvas viewport, mobile controls (on-screen touch D-pad), and instructions.
- **Styling ([style.css](file:///d:/Snakgame/Snakegame/web/style.css))**: Premium dark cyan and purple neon palette, CSS gradients, blur filters for glassmorphism, responsive grid adjustments, and glows.
- **Logic & Audio Engine ([app.js](file:///d:/Snakgame/Snakegame/web/app.js))**: 
  - **Game loop**: Keeps rendering smooth at 60fps while processing fixed physics ticks based on the chosen difficulty level.
  - **Sound Synth**: Implements the Web Audio API using `OscillatorNode` and envelope generators to play the exact melody and sound FX frequencies from the Java source code.
  - **Input**: Integrates arrow/WASD listeners, mobile swipes, and D-pad clicks.
  - **Persistence**: Employs browser `localStorage` to save leaderboard records.

### 3. Server & Packager ([run.js](file:///d:/Snakgame/Snakegame/run.js))
A unified orchestrator script that connects both versions:
1. Installs minimal dependencies (`qrcode-terminal` to render ASCII QR codes).
2. Triggers the Java compiler (`javac`) to rebuild source files in `src/` to `bin/`.
3. Calls the Java Archive utility (`jar`) to bundle classes into `SnakeGame.jar`.
4. Discovers the machine's local IP address (e.g. `10.42.35.121`).
5. Hosts a lightweight HTTP file server serving the `web/` assets and the compiled JAR.
6. Prints a large, scannable terminal QR code pointing to the hosted address.

---

## 🛠️ Verification & Run Instructions

### How to Run:
Ensure you have Node.js and Java JDK installed, then execute:
```bash
node run.js
```

### Server Output Example:
The console displays:
- JAR creation confirmation.
- Direct links (`http://localhost:8080` and network IPs).
- An ASCII QR code.

When scanned with a mobile phone or another device connected to the same Wi-Fi network:
- The browser opens the neon-themed HTML5 game, ready to play.
- Desktop players can click **"Download for PC"** to fetch `SnakeGame.jar` and run it locally with:
  ```bash
  java -jar SnakeGame.jar
  ```
