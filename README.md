# ♟ Chess 2026

A full-stack chess game built with **Spring Boot**, **MongoDB** and vanilla **HTML / CSS / JavaScript**.  
All chess rules are enforced by the backend — the frontend is a pure thin client that calls the REST API for every action.

---

## Table of Contents

- [Features](#features)
- [Tech Stack](#tech-stack)
- [Prerequisites](#prerequisites)
- [Getting Started](#getting-started)
- [Playing the Game](#playing-the-game)
- [REST API Reference](#rest-api-reference)
- [Project Structure](#project-structure)
- [Chess Rules Implemented](#chess-rules-implemented)
- [Configuration](#configuration)

---

## Features

- ✅ Full chess rule validation (server-side)
- ✅ All special moves: **castling**, **en passant**, **pawn promotion**
- ✅ **Check**, **checkmate** and **stalemate** detection
- ✅ Move history stored in MongoDB (every game is persisted)
- ✅ Interactive web UI with legal-move highlighting
- ✅ History navigation — step **back and forward** through every move
- ✅ Player names displayed above/below the board
- ✅ Resign button
- ✅ SLF4J structured logging on every event

---

## Tech Stack

| Layer     | Technology                              |
|-----------|-----------------------------------------|
| Backend   | Java 17 · Spring Boot 3.5 · Spring Web  |
| Database  | MongoDB (via Spring Data MongoDB)        |
| Container | Docker / Docker Compose                 |
| Frontend  | HTML5 · CSS3 · Vanilla JavaScript (ES6) |
| Build     | Maven (wrapper included)                |
| Utilities | Lombok · SLF4J                          |

---

## Prerequisites

| Tool          | Minimum version | Notes                                     |
|---------------|-----------------|-------------------------------------------|
| **JDK**       | 17              | Must be set as `JAVA_HOME`                |
| **Maven**     | 3.9 (wrapper)   | `mvnw` / `mvnw.cmd` is included           |
| **Docker**    | 24              | Required to run MongoDB                   |
| **Docker Compose** | V2        | Bundled with modern Docker Desktop        |

---

## Getting Started

### 1 — Clone / open the project

```bash
# if cloning from a repository
git clone <repo-url>
cd Chess2026
```

### 2 — Start MongoDB with Docker Compose

```bash
docker compose up -d
```

This starts a MongoDB container named `chess2026-mongodb` on port **27017** and creates a named volume so data survives restarts.

Verify the container is running:

```bash
docker ps
```

### 3 — Build and run the application

**Windows (PowerShell):**

```powershell
$env:JAVA_HOME = "C:\path\to\your\jdk17"
$env:Path      = "$env:JAVA_HOME\bin;$env:Path"
.\mvnw.cmd spring-boot:run
```

**Linux / macOS:**

```bash
export JAVA_HOME=/path/to/your/jdk17
./mvnw spring-boot:run
```

The server starts on **port 8080**.

### 4 — Open the game

Navigate to:

```
http://127.0.0.1:8080
```

> You can also build a runnable JAR with `.\mvnw.cmd package -DskipTests` and run it with `java -jar target/Chess2026-0.0.1-SNAPSHOT.jar`.

### Stopping everything

```bash
# Stop the Spring Boot app
Ctrl + C

# Stop and remove the MongoDB container (data is preserved in the volume)
docker compose down

# Stop AND delete all game data
docker compose down -v
```

---

## Playing the Game

### Starting a new game

1. Open `http://127.0.0.1:8080`
2. Click **New Game**
3. Enter the **Black player** name (will appear at the top of the board)
4. Enter the **White player** name (will appear at the bottom)
5. Click **Start Game**

### The board

```
        ♛  Black Player
  ┌─────────────────────┐
8 │ ♜ ♞ ♝ ♛ ♚ ♝ ♞ ♜ │
7 │ ♟ ♟ ♟ ♟ ♟ ♟ ♟ ♟ │
6 │                     │
5 │                     │
4 │                     │
3 │                     │
2 │ ♙ ♙ ♙ ♙ ♙ ♙ ♙ ♙ │
1 │ ♖ ♘ ♗ ♕ ♔ ♗ ♘ ♖ │
  └─────────────────────┘
    a  b  c  d  e  f  g  h
        ♕  White Player
```

- **White** always moves first
- The **green pulsing dot** next to the active player's name shows whose turn it is
- The **header bar** shows the current status (turn, check, checkmate…)

### Making a move

1. **Click your piece** — legal destination squares are highlighted:
   - 🟢 **Dot** on an empty square — the piece can move there
   - 🔵 **Ring** around an opponent piece — the piece can capture it
2. **Click a highlighted square** to execute the move
3. The board updates immediately and it becomes your opponent's turn

### Pawn promotion

When a pawn reaches the opposite end of the board a **promotion dialog** appears automatically.  
Choose **Queen**, **Rook**, **Bishop** or **Knight**.  
The move is only sent to the server after you choose.

### Check & Checkmate

- When a king is in **check** the header turns orange and that king's square is highlighted red
- **Checkmate** ends the game and a result modal appears

### Navigating move history

| Control | Action |
|---------|--------|
| **◀** button or **← arrow key** | Step one move back |
| **▶** button or **→ arrow key** | Step one move forward |
| Click any move in the **Move History** list | Jump directly to that position |
| **⏭ Latest** button | Return to the live board position |

> While viewing history the board is **read-only** — you must return to the latest position to continue playing.

The move counter at the centre of the navigation row always shows `current / total` moves.

### Resigning

Click the **Resign** button (bottom of the side panel) to concede the game.  
A confirmation prompt appears before the resign is sent to the server.

---

## REST API Reference

Base URL: `http://127.0.0.1:8080/api/games`

All endpoints return and accept **JSON**. Errors return `{ "error": "…", "timestamp": "…" }`.

### Games

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/games` | Create a new game |
| `GET`  | `/api/games` | List all games |
| `GET`  | `/api/games/{id}` | Get full game state |
| `GET`  | `/api/games/player/{name}` | Find games by player name |

**Create game request body:**

```json
{
  "whitePlayer": "Alice",
  "blackPlayer": "Bob"
}
```

### Moves

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/games/{id}/moves` | Submit a move |
| `GET`  | `/api/games/{id}/moves` | Full move history |

**Move request body:**

```json
{
  "from": "e2",
  "to":   "e4"
}
```

For **pawn promotion** add the optional field:

```json
{
  "from": "e7",
  "to":   "e8",
  "promotionPiece": "QUEEN"
}
```

> `promotionPiece` values: `QUEEN` | `ROOK` | `BISHOP` | `KNIGHT` (defaults to `QUEEN` if omitted)

**Example move response (abbreviated):**

```json
{
  "id": "6859a1f2c3d4e5f6a7b8c9d0",
  "whitePlayer": "Alice",
  "blackPlayer": "Bob",
  "currentTurn": "BLACK",
  "status": "IN_PROGRESS",
  "board": {
    "e4": { "type": "PAWN", "color": "WHITE" },
    "e1": { "type": "KING", "color": "WHITE" }
  },
  "moves": [
    {
      "moveNumber": 1,
      "from": "e2",
      "to": "e4",
      "pieceType": "PAWN",
      "color": "WHITE",
      "capture": false,
      "check": false,
      "timestamp": "2026-06-24T10:00:00"
    }
  ],
  "enPassantTarget": "e3"
}
```

### Legal moves

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/games/{id}/legal-moves` | All legal moves for the current player |
| `GET` | `/api/games/{id}/legal-moves/{pos}` | Legal moves for the piece at a specific square |

**Response for `/legal-moves`:**

```json
{
  "e2": ["e3", "e4"],
  "g1": ["f3", "h3"],
  "b1": ["a3", "c3"]
}
```

### History

| Method | Path | Description |
|--------|------|-------------|
| `GET` | `/api/games/{id}/history/{n}` | Board state after exactly N moves (0 = start) |

**Response:**

```json
{
  "board": { "e4": { "type": "PAWN", "color": "WHITE" }, "…": "…" },
  "moveNumber": 1,
  "totalMoves": 10,
  "currentTurn": "BLACK"
}
```

### Resign

| Method | Path | Description |
|--------|------|-------------|
| `POST` | `/api/games/{id}/resign?color=WHITE` | Resign as the given color |

### Game statuses

| Value | Meaning |
|-------|---------|
| `IN_PROGRESS` | Game is ongoing |
| `CHECK` | The current player's king is in check |
| `CHECKMATE` | Current player is checkmated — game over |
| `STALEMATE` | No legal moves, but not in check — draw |
| `RESIGNED` | A player resigned |
| `DRAW` | Draw by agreement (future) |

---

## Project Structure

```
Chess2026/
├── compose.yaml                          # Docker Compose — MongoDB
├── pom.xml                               # Maven build descriptor
│
├── src/main/
│   ├── java/se/joakimonnhage/chess2026/
│   │   ├── Application.java              # Spring Boot entry point
│   │   │
│   │   ├── controller/
│   │   │   └── GameController.java       # REST endpoints
│   │   │
│   │   ├── service/
│   │   │   ├── GameService.java          # Game lifecycle & persistence
│   │   │   └── MoveValidatorService.java # All chess rule logic
│   │   │
│   │   ├── model/
│   │   │   ├── Game.java                 # MongoDB document
│   │   │   ├── Move.java                 # Embedded move record
│   │   │   ├── Piece.java                # { type, color }
│   │   │   ├── Color.java                # WHITE / BLACK
│   │   │   ├── PieceType.java            # KING QUEEN ROOK BISHOP KNIGHT PAWN
│   │   │   └── GameStatus.java           # IN_PROGRESS CHECK CHECKMATE …
│   │   │
│   │   ├── repository/
│   │   │   └── GameRepository.java       # Spring Data MongoDB repository
│   │   │
│   │   ├── dto/
│   │   │   ├── CreateGameRequest.java
│   │   │   ├── MoveRequest.java
│   │   │   └── BoardStateResponse.java   # History endpoint response
│   │   │
│   │   └── exception/
│   │       ├── GameNotFoundException.java
│   │       ├── InvalidMoveException.java
│   │       └── GlobalExceptionHandler.java
│   │
│   └── resources/
│       ├── application.yml               # Spring & MongoDB config
│       └── static/                       # Served at http://127.0.0.1:8080
│           ├── index.html                # Landing / new-game page
│           ├── game.html                 # Board & move history page
│           ├── css/chess.css             # All styles
│           └── js/game.js                # Frontend game logic
│
└── src/test/
    └── java/se/joakimonnhage/chess2026/
        ├── ApplicationTests.java
        ├── TestChess2026Application.java
        └── TestcontainersConfiguration.java
```

---

## Chess Rules Implemented

| Rule | Status |
|------|--------|
| All standard piece movements | ✅ |
| Cannot move into check | ✅ |
| Discovered check / pin detection | ✅ |
| **Castling** (kingside & queenside) | ✅ |
| Castling through or into check blocked | ✅ |
| **En passant** | ✅ |
| **Pawn promotion** | ✅ |
| **Check** detection | ✅ |
| **Checkmate** detection | ✅ |
| **Stalemate** detection | ✅ |
| Fifty-move rule / threefold repetition | ❌ _(future)_ |

---

## Configuration

`src/main/resources/application.yml`

```yaml
spring:
  application:
    name: Chess2026
  data:
    mongodb:
      host: localhost
      port: 27017
      database: chess2026
      username: root
      password: secret
      authentication-database: admin

logging:
  level:
    se.joakimonnhage.chess2026: DEBUG   # change to INFO to reduce verbosity
```

MongoDB credentials must match `compose.yaml`:

```yaml
environment:
  - MONGO_INITDB_ROOT_USERNAME=root
  - MONGO_INITDB_ROOT_PASSWORD=secret
  - MONGO_INITDB_DATABASE=chess2026
```

---

## Logging

The application logs every significant event using SLF4J:

| Level | Examples |
|-------|---------|
| `INFO` | Game created, move saved, checkmate, resignation |
| `WARN` | Illegal move rejected, game not found |
| `DEBUG` | Turn switches, en passant target, legal move counts |

Set `se.joakimonnhage.chess2026: INFO` in `application.yml` for quieter output in production.

---

*Built with ♟ by Joakim Onnhage — 2026*

