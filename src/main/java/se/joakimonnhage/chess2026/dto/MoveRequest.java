package se.joakimonnhage.chess2026.dto;

import lombok.Data;
import se.joakimonnhage.chess2026.model.PieceType;

@Data
public class MoveRequest {
    /** Source square in algebraic notation, e.g. "e2" */
    private String from;
    /** Destination square in algebraic notation, e.g. "e4" */
    private String to;
    /** Only required when a pawn reaches the back rank. Defaults to QUEEN if omitted. */
    private PieceType promotionPiece;
}

