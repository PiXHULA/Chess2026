package se.joakimonnhage.chess2026.service;

import org.springframework.stereotype.Service;
import se.joakimonnhage.chess2026.model.*;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Validates chess moves and detects check / checkmate / stalemate.
 *
 * Board coordinate convention used throughout:
 *   col : 'a'=0 … 'h'=7
 *   row : '1'=0 … '8'=7
 *
 * White pieces start on ranks 1-2 (rows 0-1) and advance toward rank 8 (+row).
 * Black pieces start on ranks 7-8 (rows 6-7) and advance toward rank 1 (-row).
 */
@Service
public class MoveValidatorService {

    private static final int minCol = 0;
    private static final int maxCol = 7;
    private static final int minRow = 0;
    private static final int maxRow = 7;

    private int col(String pos) {
        return pos.charAt(0) - 'a';
    }
    private int row(String pos) {
        return pos.charAt(1) - '1';
    }

    // -------------------------------------------------------------------------
    // Position helpers
    // -------------------------------------------------------------------------

    /** Converts (column, row) to algebraic notation, or null if out of bounds. */
    private String toPos(int column, int row) {
        if (column < minCol || column > maxCol || row < minRow || row > maxRow) return null;
        return "" + (char) ('a' + column) + (char) ('1' + row);
    }


    // -------------------------------------------------------------------------
    // Public API
    // -------------------------------------------------------------------------

    /**
     * Returns true if the move from→to is fully legal for the current player.
     */
    public boolean isValidMove(Game game, String from, String to) {
        Piece piece = game.getBoard().get(from);
        if (piece == null) return false;
        if (piece.getColor() != game.getCurrentTurn()) return false;
        return getLegalMoves(game, from).contains(to);
    }

    /**
     * Returns all legal destination squares for the piece at {@code from}.
     * Only squares that do NOT leave the mover's king in check are included.
     */
    public List<String> getLegalMoves(Game game, String from) {
        return getPseudoLegalMoves(game, from).stream()
                .filter(to -> !wouldLeaveKingInCheck(game, from, to))
                .collect(Collectors.toList());
    }

    /**
     * Returns a map of { from → [legalDestinations] } for every piece of {@code color}.
     */
    public Map<String, List<String>> getAllLegalMoves(Game game, Color color) {
        Map<String, List<String>> result = new LinkedHashMap<>();
        for (Map.Entry<String, Piece> entry : game.getBoard().entrySet()) {
            if (entry.getValue().getColor() == color) {
                List<String> moves = getLegalMoves(game, entry.getKey());
                if (!moves.isEmpty()) result.put(entry.getKey(), moves);
            }
        }
        return result;
    }

    public boolean isInCheck(Game game, Color color) {
        String kingPos = findKing(game.getBoard(), color);
        if (kingPos == null) return false;
        return isSquareAttackedBy(game, kingPos, color.opposite());
    }

    public boolean isCheckmate(Game game, Color color) {
        return isInCheck(game, color) && !hasLegalMoves(game, color);
    }

    public boolean isStalemate(Game game, Color color) {
        return !isInCheck(game, color) && !hasLegalMoves(game, color);
    }

    public boolean hasLegalMoves(Game game, Color color) {
        return game.getBoard().entrySet().stream()
                .filter(e -> e.getValue().getColor() == color)
                .anyMatch(e -> !getLegalMoves(game, e.getKey()).isEmpty());
    }

    // -------------------------------------------------------------------------
    // Pseudo-legal move generation  (ignores whether own king is left in check)
    // -------------------------------------------------------------------------

    private List<String> getPseudoLegalMoves(Game game, String from) {
        Piece piece = game.getBoard().get(from);
        if (piece == null) {
            return Collections.emptyList();
        }
        Map<String, Piece> board = game.getBoard();
        return switch (piece.getType()) {
            case PAWN   -> getPawnMoves(game, from, piece);
            case KNIGHT -> getKnightMoves(board, from, piece.getColor());
            case BISHOP -> slidingMoves(board, from, piece.getColor(), new int[][]{{1,1},{1,-1},{-1,1},{-1,-1}});
            case ROOK   -> slidingMoves(board, from, piece.getColor(), new int[][]{{1,0},{-1,0},{0,1},{0,-1}});
            case QUEEN  -> slidingMoves(board, from, piece.getColor(), new int[][]{{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}});
            case KING   -> getKingMoves(game, from, piece);
        };
    }

    // --- Sliding pieces (Bishop, Rook, Queen) ---

    /**
     * Generates moves for sliding pieces along the given direction vectors.
     * Stops at the first piece encountered; captures opponent pieces (adds the
     * square) but cannot continue past them.
     */
    private List<String> slidingMoves(Map<String, Piece> board, String from, Color color, int[][] dirs) {
        List<String> moves = new ArrayList<>();
        int c = this.col(from);
        int r = this.row(from);
        for (int[] dir : dirs) {
            int nc = c + dir[0], nr = r + dir[1];
            while (nc >= 0 && nc < 8 && nr >= 0 && nr < 8) {
                String position = toPos(nc, nr);
                Piece pieceAtPosition = board.get(position);
                if (pieceAtPosition == null) {
                    moves.add(position);
                } else {
                    if (pieceAtPosition.getColor() != color) {
                        moves.add(position); // capture
                    }
                    break;                                       // blocked
                }
                nc += dir[0];
                nr += dir[1];
            }
        }
        return moves;
    }

    // --- Knight ---

    private List<String> getKnightMoves(Map<String, Piece> board, String from, Color color) {
        List<String> moves = new ArrayList<>();
        int c = col(from), r = row(from);
        for (int[] off : new int[][]{{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}}) {
            String pos = toPos(c + off[0], r + off[1]);
            if (pos != null) {
                Piece p = board.get(pos);
                if (p == null || p.getColor() != color) moves.add(pos);
            }
        }
        return moves;
    }

    // --- Pawn ---

    /**
     * Generates pawn moves including two-square advance, diagonal captures and
     * en-passant. Promotion is handled later when the move is applied.
     */
    private List<String> getPawnMoves(Game game, String from, Piece piece) {
        List<String> moves = new ArrayList<>();
        Map<String, Piece> board = game.getBoard();
        int c = col(from), r = row(from);
        Color color  = piece.getColor();
        int dir      = (color == Color.WHITE) ? 1 : -1;
        int startRow = (color == Color.WHITE) ? 1 : 6;

        // One square forward
        String oneForward = toPos(c, r + dir);
        if (oneForward != null && !board.containsKey(oneForward)) {
            moves.add(oneForward);
            // Two squares forward from starting rank
            if (r == startRow) {
                String twoForward = toPos(c, r + 2 * dir);
                if (twoForward != null && !board.containsKey(twoForward)) moves.add(twoForward);
            }
        }

        // Diagonal captures (including en passant)
        for (int dc : new int[]{-1, 1}) {
            String captureSquare = toPos(c + dc, r + dir);
            if (captureSquare == null) continue;
            Piece target = board.get(captureSquare);
            if (target != null && target.getColor() != color) moves.add(captureSquare);
            if (captureSquare.equals(game.getEnPassantTarget()))  moves.add(captureSquare);
        }

        return moves;
    }

    // --- King ---

    /**
     * Generates normal king moves plus castling.
     *
     * Castling conditions enforced here:
     *   - Neither king nor the relevant rook has previously moved.
     *   - All squares between king and rook are empty.
     *   - The king is not currently in check.
     *   - The king does not pass through a square under attack.
     *   (The final square is verified by the wouldLeaveKingInCheck filter.)
     */
    private List<String> getKingMoves(Game game, String from, Piece piece) {
        List<String> moves = new ArrayList<>();
        Map<String, Piece> board = game.getBoard();
        Color color   = piece.getColor();
        Color opponent = color.opposite();
        int column = this.col(from);
        int row = this.row(from);

        // Normal one-square moves
        for (int[] off : new int[][]{{-1,-1},{-1,0},{-1,1},{0,-1},{0,1},{1,-1},{1,0},{1,1}}) {
            String pos = toPos(column + off[0], row + off[1]);
            if (pos != null) {
                Piece p = board.get(pos);
                if (p == null || p.getColor() != color) moves.add(pos);
            }
        }

        // Castling – only possible when the king is not in check
        boolean kingMoved = (color == Color.WHITE) ? game.isWhiteKingMoved() : game.isBlackKingMoved();
        if (!kingMoved && !isInCheck(game, color)) {

            // Kingside: king e→g, rook h→f
            boolean ksRookMoved = (color == Color.WHITE) ? game.isWhiteKingsideRookMoved() : game.isBlackKingsideRookMoved();
            if (!ksRookMoved) {
                String f = toPos(5, row), g = toPos(6, row), h = toPos(7, row);
                Piece rook = board.get(h);
                if (rook != null && rook.getType() == PieceType.ROOK && rook.getColor() == color
                        && !board.containsKey(f) && !board.containsKey(g)
                        && !isSquareAttackedBy(game, f, opponent)
                        && !isSquareAttackedBy(game, g, opponent)) {
                    moves.add(g);
                }
            }

            // Queenside: king e→column, rook a→d
            boolean qsRookMoved = (color == Color.WHITE) ? game.isWhiteQueensideRookMoved() : game.isBlackQueensideRookMoved();
            if (!qsRookMoved) {
                String b = toPos(1, row), cq = toPos(2, row), d = toPos(3, row), a = toPos(0, row);
                Piece rook = board.get(a);
                if (rook != null && rook.getType() == PieceType.ROOK && rook.getColor() == color
                        && !board.containsKey(b) && !board.containsKey(cq) && !board.containsKey(d)
                        && !isSquareAttackedBy(game, d, opponent)
                        && !isSquareAttackedBy(game, cq, opponent)) {
                    moves.add(cq);
                }
            }
        }

        return moves;
    }

    // -------------------------------------------------------------------------
    // Check detection helpers
    // -------------------------------------------------------------------------

    /** Returns true if {@code square} is attacked by any piece of {@code attackerColor}. */
    public boolean isSquareAttackedBy(Game game, String square, Color attackerColor) {
        for (Map.Entry<String, Piece> entry : game.getBoard().entrySet()) {
            if (entry.getValue().getColor() == attackerColor
                    && getAttackSquares(game.getBoard(), entry.getKey(), entry.getValue()).contains(square)) {
                return true;
            }
        }
        return false;
    }

    /**
     * Returns the squares a piece directly threatens (for check detection).
     * For pawns this is the diagonal attack squares ONLY (not the forward move).
     */
    private List<String> getAttackSquares(Map<String, Piece> board, String from, Piece piece) {
        return switch (piece.getType()) {
            case PAWN   -> pawnAttackSquares(from, piece.getColor());
            case KNIGHT -> knightAttackSquares(from);
            case BISHOP -> slidingMoves(board, from, piece.getColor(), new int[][]{{1,1},{1,-1},{-1,1},{-1,-1}});
            case ROOK   -> slidingMoves(board, from, piece.getColor(), new int[][]{{1,0},{-1,0},{0,1},{0,-1}});
            case QUEEN  -> slidingMoves(board, from, piece.getColor(), new int[][]{{1,0},{-1,0},{0,1},{0,-1},{1,1},{1,-1},{-1,1},{-1,-1}});
            case KING   -> kingAttackSquares(from);
        };
    }

    private List<String> pawnAttackSquares(String from, Color color) {
        List<String> squares = new ArrayList<>();
        int c = col(from), r = row(from);
        int dir = (color == Color.WHITE) ? 1 : -1;
        String left = toPos(c - 1, r + dir);
        String right = toPos(c + 1, r + dir);
        if (left  != null) squares.add(left);
        if (right != null) squares.add(right);
        return squares;
    }

    private List<String> knightAttackSquares(String from) {
        List<String> squares = new ArrayList<>();
        int c = col(from), r = row(from);
        for (int[] off : new int[][]{{-2,-1},{-2,1},{-1,-2},{-1,2},{1,-2},{1,2},{2,-1},{2,1}}) {
            String pos = toPos(c + off[0], r + off[1]);
            if (pos != null) squares.add(pos);
        }
        return squares;
    }

    private List<String> kingAttackSquares(String from) {
        List<String> squares = new ArrayList<>();
        int c = col(from), r = row(from);
        for (int[] off : new int[][]{{-1,-1},{-1,0},{-1,1},{0,-1},{0,1},{1,-1},{1,0},{1,1}}) {
            String pos = toPos(c + off[0], r + off[1]);
            if (pos != null) squares.add(pos);
        }
        return squares;
    }

    // -------------------------------------------------------------------------
    // Simulated move – used to filter illegal moves that expose the king
    // -------------------------------------------------------------------------

    /**
     * Returns true if applying from→to would leave the moving player's king in check.
     * Handles en-passant capture and castling rook relocation in the simulation.
     */
    private boolean wouldLeaveKingInCheck(Game game, String from, String to) {
        Piece piece = game.getBoard().get(from);
        Map<String, Piece> boardCopy = new HashMap<>(game.getBoard());

        // En-passant: also remove the captured pawn
        if (piece.getType() == PieceType.PAWN && to.equals(game.getEnPassantTarget())) {
            // The captured pawn sits on the same column as the target square but on the
            // moving pawn's own row (opposite to the pawn's advance direction).
            int dir = (piece.getColor() == Color.WHITE) ? 1 : -1;
            boardCopy.remove(toPos(col(to), row(to) - dir));
        }

        // Move the piece (captures the occupant of 'to' implicitly via put)
        boardCopy.remove(from);
        boardCopy.put(to, piece);

        // Castling: also relocate the rook
        if (piece.getType() == PieceType.KING && Math.abs(col(from) - col(to)) == 2) {
            int r = row(from);
            if (col(to) == 6) { // kingside
                boardCopy.remove(toPos(7, r));
                boardCopy.put(toPos(5, r), new Piece(PieceType.ROOK, piece.getColor()));
            } else {            // queenside
                boardCopy.remove(toPos(0, r));
                boardCopy.put(toPos(3, r), new Piece(PieceType.ROOK, piece.getColor()));
            }
        }

        // Minimal temporary game carrying only the board
        Game tempGame = new Game();
        tempGame.setBoard(boardCopy);

        return isInCheck(tempGame, piece.getColor());
    }

    // -------------------------------------------------------------------------
    // Utility
    // -------------------------------------------------------------------------

    private String findKing(Map<String, Piece> board, Color color) {
        return board.entrySet().stream()
                .filter(e -> e.getValue().getType() == PieceType.KING && e.getValue().getColor() == color)
                .map(Map.Entry::getKey)
                .findFirst()
                .orElse(null);
    }
}

