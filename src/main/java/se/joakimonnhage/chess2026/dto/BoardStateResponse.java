package se.joakimonnhage.chess2026.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import se.joakimonnhage.chess2026.model.Color;
import se.joakimonnhage.chess2026.model.Piece;

import java.util.Map;

/**
 * Snapshot of the board at a specific move number.
 * Used by the history navigation endpoint.
 */
@Data
@AllArgsConstructor
public class BoardStateResponse {
    private Map<String, Piece> board;
    private int moveNumber;   // 0 = initial position, N = after N moves
    private int totalMoves;
    private Color currentTurn;
}

