package se.joakimonnhage.chess2026.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import se.joakimonnhage.chess2026.dto.BoardStateResponse;
import se.joakimonnhage.chess2026.exception.GameNotFoundException;
import se.joakimonnhage.chess2026.exception.InvalidMoveException;
import se.joakimonnhage.chess2026.model.*;
import se.joakimonnhage.chess2026.repository.GameRepository;

import java.time.LocalDateTime;
import java.util.*;

/**
 * Manages chess game lifecycle: creation, move execution and queries.
 *
 * All chess-rule validation is delegated to {@link MoveValidatorService}.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class GameService {

    private final GameRepository gameRepository;
    private final MoveValidatorService moveValidator;

    // -------------------------------------------------------------------------
    // Position helpers (mirrors MoveValidatorService for board manipulation)
    // -------------------------------------------------------------------------

    private String toPos(int col, int row) {
        return "" + (char) ('a' + col) + (char) ('1' + row);
    }

    private int col(String pos) { return pos.charAt(0) - 'a'; }
    private int row(String pos) { return pos.charAt(1) - '1'; }

    // -------------------------------------------------------------------------
    // Game creation
    // -------------------------------------------------------------------------

    public Game createGame(String whitePlayer, String blackPlayer) {
        String white = (whitePlayer != null && !whitePlayer.isBlank()) ? whitePlayer : "White";
        String black = (blackPlayer != null && !blackPlayer.isBlank()) ? blackPlayer : "Black";
        log.info("Creating new game – white='{}' black='{}'", white, black);

        Game game = new Game();
        game.setWhitePlayer(white);
        game.setBlackPlayer(black);
        game.setBoard(initializeBoard());
        game.setCurrentTurn(Color.WHITE);
        game.setStatus(GameStatus.IN_PROGRESS);
        game.setMoves(new ArrayList<>());
        game.setCreatedAt(LocalDateTime.now());
        game.setUpdatedAt(LocalDateTime.now());

        Game saved = gameRepository.save(game);
        log.info("Game saved – id={} white='{}' black='{}'", saved.getId(), white, black);
        return saved;
    }

    /**
     * Places the 32 pieces in their standard starting positions.
     *
     * Rank 1 (row=0): White back rank  – R N B Q K B N R
     * Rank 2 (row=1): White pawns
     * Rank 7 (row=6): Black pawns
     * Rank 8 (row=7): Black back rank  – R N B Q K B N R
     */
    private Map<String, Piece> initializeBoard() {
        Map<String, Piece> board = new HashMap<>();

        // White back rank
        board.put("a1", new Piece(PieceType.ROOK,   Color.WHITE));
        board.put("b1", new Piece(PieceType.KNIGHT, Color.WHITE));
        board.put("c1", new Piece(PieceType.BISHOP, Color.WHITE));
        board.put("d1", new Piece(PieceType.QUEEN,  Color.WHITE));
        board.put("e1", new Piece(PieceType.KING,   Color.WHITE));
        board.put("f1", new Piece(PieceType.BISHOP, Color.WHITE));
        board.put("g1", new Piece(PieceType.KNIGHT, Color.WHITE));
        board.put("h1", new Piece(PieceType.ROOK,   Color.WHITE));
        for (char c = 'a'; c <= 'h'; c++) board.put(c + "2", new Piece(PieceType.PAWN, Color.WHITE));

        // Black back rank
        board.put("a8", new Piece(PieceType.ROOK,   Color.BLACK));
        board.put("b8", new Piece(PieceType.KNIGHT, Color.BLACK));
        board.put("c8", new Piece(PieceType.BISHOP, Color.BLACK));
        board.put("d8", new Piece(PieceType.QUEEN,  Color.BLACK));
        board.put("e8", new Piece(PieceType.KING,   Color.BLACK));
        board.put("f8", new Piece(PieceType.BISHOP, Color.BLACK));
        board.put("g8", new Piece(PieceType.KNIGHT, Color.BLACK));
        board.put("h8", new Piece(PieceType.ROOK,   Color.BLACK));
        for (char c = 'a'; c <= 'h'; c++) board.put(c + "7", new Piece(PieceType.PAWN, Color.BLACK));

        return board;
    }

    // -------------------------------------------------------------------------
    // Move execution
    // -------------------------------------------------------------------------

    /**
     * Validates and applies a move, then persists the updated game state.
     *
     * @param promotionPiece piece type chosen for pawn promotion; defaults to QUEEN when null.
     */
    public Game makeMove(String gameId, String from, String to, PieceType promotionPiece) {
        log.info("makeMove – game={} from={} to={} promotion={}", gameId, from, to, promotionPiece);
        Game game = getGame(gameId);

        // Guard: game must still be playable
        if (isGameOver(game.getStatus())) {
            log.warn("Move rejected – game={} is already over (status={})", gameId, game.getStatus());
            throw new InvalidMoveException("Game is already over (status: " + game.getStatus() + ")");
        }

        // Guard: move must be legal
        if (!moveValidator.isValidMove(game, from, to)) {
            log.warn("Illegal move rejected – game={} {} → {} (turn={})", gameId, from, to, game.getCurrentTurn());
            throw new InvalidMoveException("Illegal move: " + from + " → " + to);
        }

        Map<String, Piece> board = game.getBoard();
        Piece movingPiece = board.get(from);
        log.debug("Moving {} {} from {} to {}", movingPiece.getColor(), movingPiece.getType(), from, to);

        // Build the move record
        Move move = new Move();
        move.setMoveNumber(game.getMoves().size() + 1);
        move.setFrom(from);
        move.setTo(to);
        move.setPieceType(movingPiece.getType());
        move.setColor(movingPiece.getColor());
        move.setTimestamp(LocalDateTime.now());

        // Regular capture?
        Piece captured = board.get(to);
        if (captured != null) {
            move.setCapture(true);
            move.setCapturedPieceType(captured.getType());
            log.debug("Capture – {} {} taken at {}", captured.getColor(), captured.getType(), to);
        }

        // --- En passant ---
        boolean isEnPassant = movingPiece.getType() == PieceType.PAWN
                && to.equals(game.getEnPassantTarget());
        if (isEnPassant) {
            int dir = (movingPiece.getColor() == Color.WHITE) ? 1 : -1;
            String capturedPawnPos = toPos(col(to), row(to) - dir);
            board.remove(capturedPawnPos);
            move.setEnPassant(true);
            move.setCapture(true);
            move.setCapturedPieceType(PieceType.PAWN);
            log.info("En passant capture – pawn removed from {}", capturedPawnPos);
        }

        // --- Castling ---
        boolean isCastling = movingPiece.getType() == PieceType.KING
                && Math.abs(col(from) - col(to)) == 2;
        if (isCastling) {
            int r = row(from);
            move.setCastling(true);
            if (col(to) == 6) { // kingside: rook h→f
                board.remove(toPos(7, r));
                board.put(toPos(5, r), new Piece(PieceType.ROOK, movingPiece.getColor()));
                move.setCastlingSide("kingside");
                log.info("Castling kingside – game={} color={}", gameId, movingPiece.getColor());
            } else {            // queenside: rook a→d
                board.remove(toPos(0, r));
                board.put(toPos(3, r), new Piece(PieceType.ROOK, movingPiece.getColor()));
                move.setCastlingSide("queenside");
                log.info("Castling queenside – game={} color={}", gameId, movingPiece.getColor());
            }
        }

        // --- Update castling rights ---
        if (movingPiece.getType() == PieceType.KING) {
            if (movingPiece.getColor() == Color.WHITE) game.setWhiteKingMoved(true);
            else                                        game.setBlackKingMoved(true);
        }
        if (movingPiece.getType() == PieceType.ROOK) {
            switch (from) {
                case "a1" -> game.setWhiteQueensideRookMoved(true);
                case "h1" -> game.setWhiteKingsideRookMoved(true);
                case "a8" -> game.setBlackQueensideRookMoved(true);
                case "h8" -> game.setBlackKingsideRookMoved(true);
            }
        }

        // --- Pawn promotion ---
        boolean isPromotion = movingPiece.getType() == PieceType.PAWN
                && (row(to) == 7 || row(to) == 0);

        // Apply the main move
        board.remove(from);
        if (isPromotion) {
            PieceType promo = (promotionPiece != null) ? promotionPiece : PieceType.QUEEN;
            board.put(to, new Piece(promo, movingPiece.getColor()));
            move.setPromotion(true);
            move.setPromotionPiece(promo);
            log.info("Pawn promoted to {} at {} – game={} color={}", promo, to, gameId, movingPiece.getColor());
        } else {
            board.put(to, movingPiece);
        }

        // --- Update en passant target ---
        if (movingPiece.getType() == PieceType.PAWN && Math.abs(row(from) - row(to)) == 2) {
            int dir = (movingPiece.getColor() == Color.WHITE) ? 1 : -1;
            String epTarget = toPos(col(from), row(from) + dir);
            game.setEnPassantTarget(epTarget);
            log.debug("En passant target set to {}", epTarget);
        } else {
            game.setEnPassantTarget(null);
        }

        // --- Switch turn ---
        Color nextTurn = game.getCurrentTurn().opposite();
        game.setCurrentTurn(nextTurn);
        log.debug("Turn switched to {}", nextTurn);

        // --- Determine new game status ---
        if (moveValidator.isInCheck(game, nextTurn)) {
            move.setCheck(true);
            if (moveValidator.isCheckmate(game, nextTurn)) {
                move.setCheckmate(true);
                game.setStatus(GameStatus.CHECKMATE);
                game.setWinner(nextTurn.opposite().name());
                log.info("CHECKMATE – game={} winner={}", gameId, game.getWinner());
            } else {
                game.setStatus(GameStatus.CHECK);
                log.info("CHECK – game={} {} is in check", gameId, nextTurn);
            }
        } else if (moveValidator.isStalemate(game, nextTurn)) {
            move.setStalemate(true);
            game.setStatus(GameStatus.STALEMATE);
            log.info("STALEMATE – game={} is a draw", gameId);
        } else {
            game.setStatus(GameStatus.IN_PROGRESS);
        }

        game.getMoves().add(move);
        game.setUpdatedAt(LocalDateTime.now());
        Game saved = gameRepository.save(game);
        log.info("Move #{} saved – game={} {} {}→{} status={}", move.getMoveNumber(),
                gameId, movingPiece.getColor(), from, to, saved.getStatus());
        return saved;
    }

    // -------------------------------------------------------------------------
    // Resign
    // -------------------------------------------------------------------------

    public Game resignGame(String gameId, Color resigningColor) {
        log.info("Resignation – game={} {} is resigning", gameId, resigningColor);
        Game game = getGame(gameId);
        if (isGameOver(game.getStatus())) {
            log.warn("Resign rejected – game={} already over (status={})", gameId, game.getStatus());
            throw new InvalidMoveException("Game is already over (status: " + game.getStatus() + ")");
        }
        game.setStatus(GameStatus.RESIGNED);
        game.setWinner(resigningColor.opposite().name());
        game.setUpdatedAt(LocalDateTime.now());
        Game saved = gameRepository.save(game);
        log.info("Game={} ended by resignation – winner={}", gameId, saved.getWinner());
        return saved;
    }

    // -------------------------------------------------------------------------
    // Queries
    // -------------------------------------------------------------------------

    public Game getGame(String gameId) {
        log.debug("Fetching game={}", gameId);
        return gameRepository.findById(gameId)
                .orElseThrow(() -> {
                    log.warn("Game not found – id={}", gameId);
                    return new GameNotFoundException("Game not found: " + gameId);
                });
    }

    public List<Game> getAllGames() {
        log.debug("Fetching all games");
        List<Game> games = gameRepository.findAll();
        log.debug("Found {} game(s) in total", games.size());
        return games;
    }

    public List<Game> getGamesByPlayer(String playerName) {
        log.debug("Fetching games for player='{}'", playerName);
        List<Game> games = gameRepository.findByWhitePlayerOrBlackPlayer(playerName, playerName);
        log.debug("Found {} game(s) for player='{}'", games.size(), playerName);
        return games;
    }

    public List<Move> getMoveHistory(String gameId) {
        log.debug("Fetching move history for game={}", gameId);
        List<Move> moves = getGame(gameId).getMoves();
        log.debug("game={} has {} move(s)", gameId, moves.size());
        return moves;
    }

    public Map<String, List<String>> getLegalMoves(String gameId) {
        log.debug("Computing all legal moves for game={}", gameId);
        Game game = getGame(gameId);
        Map<String, List<String>> moves = moveValidator.getAllLegalMoves(game, game.getCurrentTurn());
        log.debug("game={} turn={} – {} piece(s) have legal moves", gameId, game.getCurrentTurn(), moves.size());
        return moves;
    }

    public List<String> getLegalMovesForPiece(String gameId, String position) {
        log.debug("Computing legal moves for piece at {} in game={}", position, gameId);
        List<String> moves = moveValidator.getLegalMoves(getGame(gameId), position);
        log.debug("game={} position={} – {} legal destination(s): {}", gameId, position, moves.size(), moves);
        return moves;
    }

    // -------------------------------------------------------------------------
    // Board history – replay game to a specific move number
    // -------------------------------------------------------------------------

    public BoardStateResponse getBoardAtMove(String gameId, int moveNumber) {
        log.debug("Getting board state at move {} for game={}", moveNumber, gameId);
        Game game = getGame(gameId);
        List<Move> moves = game.getMoves();
        int total = moves.size();
        int target = Math.max(0, Math.min(moveNumber, total));

        Map<String, Piece> board = replayBoardToMove(moves, target);
        Color turn = (target % 2 == 0) ? Color.WHITE : Color.BLACK;

        log.debug("Returning board at move {}/{} for game={}", target, total, gameId);
        return new BoardStateResponse(board, target, total, turn);
    }

    /**
     * Reconstructs the board state by replaying the first {@code targetMove} moves
     * starting from the standard initial position. No database writes occur.
     */
    private Map<String, Piece> replayBoardToMove(List<Move> moves, int targetMove) {
        Map<String, Piece> board = initializeBoard();

        for (int i = 0; i < targetMove && i < moves.size(); i++) {
            Move move = moves.get(i);
            Piece piece = board.get(move.getFrom());
            if (piece == null) continue;

            // En passant: remove the captured pawn (not on the destination square)
            if (move.isEnPassant()) {
                int dir = (move.getColor() == Color.WHITE) ? 1 : -1;
                board.remove(toPos(col(move.getTo()), row(move.getTo()) - dir));
            }

            // Castling: also relocate the rook
            if (move.isCastling()) {
                int r = row(move.getFrom());
                if ("kingside".equals(move.getCastlingSide())) {
                    board.remove(toPos(7, r));
                    board.put(toPos(5, r), new Piece(PieceType.ROOK, move.getColor()));
                } else {
                    board.remove(toPos(0, r));
                    board.put(toPos(3, r), new Piece(PieceType.ROOK, move.getColor()));
                }
            }

            // Apply the main piece move
            board.remove(move.getFrom());
            if (move.isPromotion() && move.getPromotionPiece() != null) {
                board.put(move.getTo(), new Piece(move.getPromotionPiece(), move.getColor()));
            } else {
                board.put(move.getTo(), piece);
            }
        }

        return board;
    }

    // -------------------------------------------------------------------------
    // Internal helpers
    // -------------------------------------------------------------------------

    private boolean isGameOver(GameStatus status) {
        return status == GameStatus.CHECKMATE
                || status == GameStatus.STALEMATE
                || status == GameStatus.RESIGNED
                || status == GameStatus.DRAW;
    }
}
