package se.joakimonnhage.chess2026.model;

import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Represents a chess game stored in MongoDB.
 *
 * Board is stored as a Map where the key is the square in algebraic notation
 * (e.g. "e4") and the value is the Piece on that square. Empty squares are
 * simply absent from the map.
 *
 * Coordinate convention:
 *   col: 'a'=0 … 'h'=7
 *   row: '1'=0 … '8'=7
 *   → "a1" = White queenside rook starting square
 *   → "e8" = Black king starting square
 */
@Getter
@Setter
@NoArgsConstructor
@Document(collection = "games")
public class Game {

    @Id
    private String id;

    private String whitePlayer;
    private String blackPlayer;

    /** Active pieces on the board. Key = algebraic position ("a1"…"h8"). */
    private Map<String, Piece> board = new HashMap<>();

    private Color currentTurn = Color.WHITE;
    private GameStatus status = GameStatus.IN_PROGRESS;

    /** Full move history, newest last. */
    private List<Move> moves = new ArrayList<>();

    /** Name of the winning color ("WHITE" / "BLACK"), null if game is ongoing. */
    private String winner;

    /**
     * The square that can be captured via en passant on the very next move, or
     * null if en passant is not available. Set when a pawn advances two squares.
     * Example: white pawn e2→e4 sets this to "e3".
     */
    private String enPassantTarget;

    // ---- Castling rights ----
    private boolean whiteKingMoved;
    private boolean blackKingMoved;
    private boolean whiteKingsideRookMoved;
    private boolean whiteQueensideRookMoved;
    private boolean blackKingsideRookMoved;
    private boolean blackQueensideRookMoved;

    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}

