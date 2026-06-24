package se.joakimonnhage.chess2026.model;

import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

/**
 * Represents a single move made in a chess game.
 * Stored as an embedded document inside the Game document.
 */
@Data
@NoArgsConstructor
public class Move {
    private int moveNumber;
    private String from;          // e.g. "e2"
    private String to;            // e.g. "e4"
    private PieceType pieceType;
    private Color color;
    private PieceType capturedPieceType;
    private PieceType promotionPiece;
    private boolean capture;
    private boolean castling;
    private String castlingSide;  // "kingside" or "queenside"
    private boolean enPassant;
    private boolean promotion;
    private boolean check;
    private boolean checkmate;
    private boolean stalemate;
    private LocalDateTime timestamp;
}

