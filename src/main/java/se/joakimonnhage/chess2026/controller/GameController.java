package se.joakimonnhage.chess2026.controller;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import se.joakimonnhage.chess2026.dto.BoardStateResponse;
import se.joakimonnhage.chess2026.dto.CreateGameRequest;
import se.joakimonnhage.chess2026.dto.MoveRequest;
import se.joakimonnhage.chess2026.model.Color;
import se.joakimonnhage.chess2026.model.Game;
import se.joakimonnhage.chess2026.model.Move;
import se.joakimonnhage.chess2026.service.GameService;

import java.util.List;
import java.util.Map;

/**
 * REST API for the Chess 2026 backend.
 *
 * Base path: /api/games
 *
 * Endpoints:
 *   POST   /api/games                            – create a new game
 *   GET    /api/games                            – list all games
 *   GET    /api/games/{id}                       – get game state
 *   POST   /api/games/{id}/moves                 – make a move
 *   GET    /api/games/{id}/moves                 – move history
 *   GET    /api/games/{id}/legal-moves           – all legal moves for current player
 *   GET    /api/games/{id}/legal-moves/{pos}     – legal moves for a specific piece
 *   POST   /api/games/{id}/resign?color=WHITE    – resign
 *   GET    /api/games/player/{name}              – games by player name
 */
@Slf4j
@RestController
@RequestMapping("/api/games")
@CrossOrigin(origins = "*")
@RequiredArgsConstructor
public class GameController {

    private final GameService gameService;

    // -------------------------------------------------------------------------
    // Game lifecycle
    // -------------------------------------------------------------------------

    /** Create a new chess game. */
    @PostMapping
    public ResponseEntity<Game> createGame(@RequestBody CreateGameRequest request) {
        log.info("POST /api/games – creating game: white='{}' black='{}'",
                request.getWhitePlayer(), request.getBlackPlayer());
        Game game = gameService.createGame(request.getWhitePlayer(), request.getBlackPlayer());
        log.info("Game created with id={}", game.getId());
        return ResponseEntity.status(HttpStatus.CREATED).body(game);
    }

    /** Return every game stored in the database. */
    @GetMapping
    public ResponseEntity<List<Game>> getAllGames() {
        log.info("GET /api/games – fetching all games");
        List<Game> games = gameService.getAllGames();
        log.debug("Returning {} game(s)", games.size());
        return ResponseEntity.ok(games);
    }

    /** Return a single game by its MongoDB id. */
    @GetMapping("/{id}")
    public ResponseEntity<Game> getGame(@PathVariable String id) {
        log.info("GET /api/games/{} – fetching game", id);
        return ResponseEntity.ok(gameService.getGame(id));
    }

    // -------------------------------------------------------------------------
    // Moves
    // -------------------------------------------------------------------------

    /**
     * Submit a move.
     *
     * Request body example:
     * <pre>
     * {
     *   "from": "e2",
     *   "to":   "e4"
     * }
     * </pre>
     * For pawn promotion add {@code "promotionPiece": "QUEEN"} (defaults to QUEEN).
     *
     * Returns the updated game state including the new board and status.
     */
    @PostMapping("/{id}/moves")
    public ResponseEntity<Game> makeMove(@PathVariable String id,
                                         @RequestBody MoveRequest request) {
        log.info("POST /api/games/{}/moves – move: {} → {} (promotion={})",
                id, request.getFrom(), request.getTo(), request.getPromotionPiece());
        Game game = gameService.makeMove(id, request.getFrom(), request.getTo(), request.getPromotionPiece());
        log.info("Move applied – game={} status={}", id, game.getStatus());
        return ResponseEntity.ok(game);
    }

    /** Return the full move history for a game, oldest first. */
    @GetMapping("/{id}/moves")
    public ResponseEntity<List<Move>> getMoveHistory(@PathVariable String id) {
        log.info("GET /api/games/{}/moves – fetching move history", id);
        List<Move> moves = gameService.getMoveHistory(id);
        log.debug("Returning {} move(s) for game={}", moves.size(), id);
        return ResponseEntity.ok(moves);
    }

    // -------------------------------------------------------------------------
    // Legal move queries
    // -------------------------------------------------------------------------

    /**
     * Return all legal moves for every piece belonging to the player whose turn
     * it is. Response format: { "e2": ["e3","e4"], "g1": ["f3","h3"], … }
     */
    @GetMapping("/{id}/legal-moves")
    public ResponseEntity<Map<String, List<String>>> getLegalMoves(@PathVariable String id) {
        log.info("GET /api/games/{}/legal-moves – computing all legal moves", id);
        Map<String, List<String>> moves = gameService.getLegalMoves(id);
        log.debug("Legal moves for game={}: {} pieces have moves", id, moves.size());
        return ResponseEntity.ok(moves);
    }

    /**
     * Return legal destination squares for the piece on a specific square.
     * Example: GET /api/games/{id}/legal-moves/e2
     */
    @GetMapping("/{id}/legal-moves/{position}")
    public ResponseEntity<List<String>> getLegalMovesForPiece(@PathVariable String id,
                                                               @PathVariable String position) {
        log.info("GET /api/games/{}/legal-moves/{} – computing legal moves for piece", id, position);
        List<String> moves = gameService.getLegalMovesForPiece(id, position);
        log.debug("Piece at {} in game={} can move to: {}", position, id, moves);
        return ResponseEntity.ok(moves);
    }

    // -------------------------------------------------------------------------
    // Resign
    // -------------------------------------------------------------------------

    /**
     * Resign the game on behalf of a player.
     * Query parameter: {@code color=WHITE} or {@code color=BLACK}
     */
    @PostMapping("/{id}/resign")
    public ResponseEntity<Game> resignGame(@PathVariable String id,
                                            @RequestParam Color color) {
        log.info("POST /api/games/{}/resign – {} is resigning", id, color);
        Game game = gameService.resignGame(id, color);
        log.info("Game={} ended by resignation – winner={}", id, game.getWinner());
        return ResponseEntity.ok(game);
    }

    // -------------------------------------------------------------------------
    // Player queries
    // -------------------------------------------------------------------------

    /** Return all games in which the given player name appears (white or black). */
    @GetMapping("/player/{name}")
    public ResponseEntity<List<Game>> getGamesByPlayer(@PathVariable String name) {
        log.info("GET /api/games/player/{} – fetching games for player", name);
        List<Game> games = gameService.getGamesByPlayer(name);
        log.debug("Found {} game(s) for player '{}'", games.size(), name);
        return ResponseEntity.ok(games);
    }

    // -------------------------------------------------------------------------
    // History
    // -------------------------------------------------------------------------

    /**
     * Return the board state after exactly {@code moveNumber} moves have been played.
     * moveNumber=0 returns the initial position.
     * Used by the frontend back/forward navigation buttons.
     */
    @GetMapping("/{id}/history/{moveNumber}")
    public ResponseEntity<BoardStateResponse> getBoardAtMove(
            @PathVariable String id,
            @PathVariable int moveNumber) {
        log.info("GET /api/games/{}/history/{} – board state at move", id, moveNumber);
        return ResponseEntity.ok(gameService.getBoardAtMove(id, moveNumber));
    }
}
