/* ════════════════════════════════════════════════════════════
   Chess 2026 – game.js
   All game state changes call the backend controller.
   ════════════════════════════════════════════════════════════ */

'use strict';

// ── Piece unicode map ──────────────────────────────────────
const PIECES = {
    WHITE: { KING:'♔', QUEEN:'♕', ROOK:'♖', BISHOP:'♗', KNIGHT:'♘', PAWN:'♙' },
    BLACK: { KING:'♚', QUEEN:'♛', ROOK:'♜', BISHOP:'♝', KNIGHT:'♞', PAWN:'♟' }
};

const TERMINAL = ['CHECKMATE', 'STALEMATE', 'RESIGNED', 'DRAW'];
const API = '/api/games';

// ── Application state ──────────────────────────────────────
let gameId        = null;
let gameData      = null;   // latest game document from the server
let selectedSq    = null;   // currently selected square ("e2")
let legalCache    = [];     // legal destinations for selected piece
let viewingMove   = null;   // null = live; number = historical position
let promoResolve  = null;   // pending Promise resolver for promotion dialog

// ══════════════════════════════════════════════════════════
// INITIALISATION
// ══════════════════════════════════════════════════════════

document.addEventListener('DOMContentLoaded', async () => {
    const params = new URLSearchParams(window.location.search);
    gameId = params.get('gameId');
    if (!gameId) { window.location.href = '/'; return; }

    buildBoardLabels();
    await loadGame();

    // Keyboard navigation
    document.addEventListener('keydown', e => {
        if (e.key === 'ArrowLeft')  goBack();
        if (e.key === 'ArrowRight') goForward();
        if (e.key === 'Escape')     deselect();
    });
});

/** Build the static rank (8→1) and file (a→h) labels once. */
function buildBoardLabels() {
    const rankEl = document.getElementById('rank-labels');
    for (let r = 7; r >= 0; r--) {
        const d = document.createElement('div');
        d.className = 'rank-label';
        d.textContent = r + 1;
        rankEl.appendChild(d);
    }

    const fileEl = document.getElementById('file-labels');
    // left spacer aligns with rank-labels column
    const spacer = document.createElement('div');
    spacer.style.width = '24px';
    spacer.style.flexShrink = '0';
    fileEl.appendChild(spacer);
    for (let c = 0; c < 8; c++) {
        const d = document.createElement('div');
        d.className = 'file-label';
        d.textContent = String.fromCharCode(97 + c); // 'a' = 97
        fileEl.appendChild(d);
    }
}

// ══════════════════════════════════════════════════════════
// GAME LOADING
// ══════════════════════════════════════════════════════════

/** Fetch the full game from the server and refresh everything. */
async function loadGame() {
    try {
        const resp = await fetch(`${API}/${gameId}`);
        if (!resp.ok) throw new Error('Game not found (HTTP ' + resp.status + ')');
        gameData = await resp.json();

        viewingMove = null;
        deselect();
        renderAll(gameData.board);

        if (TERMINAL.includes(gameData.status)) {
            setTimeout(showGameOverModal, 600);
        }
    } catch (err) {
        toast('Could not load game: ' + err.message, true);
        setTimeout(() => window.location.href = '/', 3000);
    }
}

// ══════════════════════════════════════════════════════════
// SQUARE CLICK HANDLER
// ══════════════════════════════════════════════════════════

async function onSquareClick(pos) {
    // Viewing history → no interaction
    if (viewingMove !== null) {
        toast('Return to the latest position to play');
        return;
    }
    // Game over → no interaction
    if (TERMINAL.includes(gameData.status)) return;

    const piece = gameData.board[pos];
    const isOwnPiece = piece && piece.color === gameData.currentTurn;

    if (selectedSq !== null && legalCache.includes(pos)) {
        // ── Make a move ──
        await executeMove(selectedSq, pos);

    } else if (isOwnPiece && pos !== selectedSq) {
        // ── Select a piece and fetch its legal moves from the backend ──
        selectedSq  = pos;
        legalCache  = await fetchLegalMoves(pos);
        renderBoard(gameData.board);

    } else {
        // ── Deselect ──
        deselect();
        renderBoard(gameData.board);
    }
}

function deselect() {
    selectedSq = null;
    legalCache = [];
}

// ══════════════════════════════════════════════════════════
// MOVE EXECUTION  –  always calls POST /api/games/{id}/moves
// ══════════════════════════════════════════════════════════

async function fetchLegalMoves(pos) {
    try {
        const r = await fetch(`${API}/${gameId}/legal-moves/${pos}`);
        return r.ok ? await r.json() : [];
    } catch { return []; }
}

async function executeMove(from, to) {
    const piece = gameData.board[from];

    // Pawn promotion?
    const isPromo = piece.type === 'PAWN' &&
        ((piece.color === 'WHITE' && to[1] === '8') ||
         (piece.color === 'BLACK' && to[1] === '1'));

    let promotionPiece = null;
    if (isPromo) {
        promotionPiece = await showPromotionModal(piece.color);
        if (!promotionPiece) { deselect(); renderBoard(gameData.board); return; }
    }

    try {
        const body = { from, to };
        if (promotionPiece) body.promotionPiece = promotionPiece;

        const resp = await fetch(`${API}/${gameId}/moves`, {
            method: 'POST',
            headers: { 'Content-Type': 'application/json' },
            body: JSON.stringify(body)
        });

        if (!resp.ok) {
            const err = await resp.json().catch(() => ({}));
            toast(err.error || 'Illegal move');
            deselect();
            renderBoard(gameData.board);
            return;
        }

        gameData = await resp.json();
        viewingMove = null;
        deselect();
        renderAll(gameData.board);

        if (TERMINAL.includes(gameData.status)) {
            setTimeout(showGameOverModal, 600);
        }
    } catch (err) {
        toast('Error: ' + err.message);
    }
}

// ══════════════════════════════════════════════════════════
// HISTORY NAVIGATION  –  calls GET /api/games/{id}/history/{n}
// ══════════════════════════════════════════════════════════

async function goBack() {
    const current = viewingMove !== null ? viewingMove : gameData.moves.length;
    if (current <= 0) return;
    await jumpToMove(current - 1);
}

async function goForward() {
    const current = viewingMove !== null ? viewingMove : gameData.moves.length;
    if (current >= gameData.moves.length) return;
    await jumpToMove(current + 1);
}

/** Called when the user clicks a move in the history list. */
async function jumpToMove(n) {
    try {
        const resp = await fetch(`${API}/${gameId}/history/${n}`);
        if (!resp.ok) return;
        const state = await resp.json();

        viewingMove = state.moveNumber;
        deselect();
        renderBoard(state.board);
        renderMoveList();
        updateNavControls();
    } catch (err) {
        toast('History error: ' + err.message);
    }
}

function returnToLatest() {
    viewingMove = null;
    deselect();
    renderAll(gameData.board);
}

// ══════════════════════════════════════════════════════════
// RESIGN  –  calls POST /api/games/{id}/resign
// ══════════════════════════════════════════════════════════

async function resignGame() {
    if (TERMINAL.includes(gameData.status)) return;
    if (!confirm(`Resign as ${gameData.currentTurn}? This cannot be undone.`)) return;

    try {
        const resp = await fetch(`${API}/${gameId}/resign?color=${gameData.currentTurn}`, {
            method: 'POST'
        });
        if (!resp.ok) throw new Error('HTTP ' + resp.status);
        gameData = await resp.json();
        viewingMove = null;
        renderAll(gameData.board);
        showGameOverModal();
    } catch (err) {
        toast('Could not resign: ' + err.message);
    }
}

// ══════════════════════════════════════════════════════════
// RENDERING
// ══════════════════════════════════════════════════════════

function renderAll(board) {
    renderBoard(board);
    renderMoveList();
    renderStatus();
    updateNavControls();
}

/** Renders all 64 squares from the given board map. */
function renderBoard(board) {
    const el = document.getElementById('chess-board');
    el.innerHTML = '';

    // Determine last-move squares for highlighting
    const moves     = gameData ? (gameData.moves || []) : [];
    const effective = viewingMove !== null ? viewingMove : moves.length;
    const lastMove  = effective > 0 ? moves[effective - 1] : null;

    // King in check?
    const inCheck = gameData && gameData.status === 'CHECK' && viewingMove === null;
    let checkSquare = null;
    if (inCheck) {
        checkSquare = findKing(board, gameData.currentTurn);
    }

    for (let row = 7; row >= 0; row--) {
        for (let col = 0; col < 8; col++) {
            const pos   = posStr(col, row);
            const light = (col + row) % 2 === 0;
            const piece = board[pos];

            const sq = document.createElement('div');
            sq.className = 'square ' + (light ? 'light' : 'dark');
            sq.dataset.pos = pos;

            // Highlights (order matters – later class may override bg)
            if (lastMove && (pos === lastMove.from || pos === lastMove.to)) {
                sq.classList.add('last-move');
            }
            if (pos === checkSquare)               sq.classList.add('in-check');
            if (pos === selectedSq)                sq.classList.add('selected');
            else if (legalCache.includes(pos))     sq.classList.add(piece ? 'legal-capture' : 'legal-move');

            // Piece
            if (piece) {
                const span = document.createElement('span');
                span.className = 'piece ' + (piece.color === 'WHITE' ? 'piece-white' : 'piece-black');
                span.textContent = PIECES[piece.color][piece.type];
                sq.appendChild(span);
            }

            sq.addEventListener('click', () => onSquareClick(pos));
            el.appendChild(sq);
        }
    }
}

/** Renders the move list; highlights the currently viewed move. */
function renderMoveList() {
    const listEl = document.getElementById('move-list');
    const moves  = gameData ? (gameData.moves || []) : [];

    if (moves.length === 0) {
        listEl.innerHTML = '<div class="no-moves">No moves yet</div>';
        return;
    }

    // Which ply index is "active" (1-based: after ply N the viewer sees position N)
    const activePly = viewingMove !== null ? viewingMove : moves.length;

    let html = '';
    for (let i = 0; i < moves.length; i += 2) {
        const num    = i / 2 + 1;
        const wMove  = moves[i];
        const bMove  = moves[i + 1];
        const wPly   = i + 1;
        const bPly   = i + 2;

        const wClass = activePly === wPly ? 'active' : '';
        const bClass = activePly === bPly ? 'active' : '';

        html += `<div class="move-row">
            <span class="move-num">${num}.</span>
            <span class="move-half ${wClass}" onclick="jumpToMove(${wPly})" title="View after move ${wPly}">${formatMove(wMove)}</span>`;

        if (bMove) {
            html += `<span class="move-half ${bClass}" onclick="jumpToMove(${bPly})" title="View after move ${bPly}">${formatMove(bMove)}</span>`;
        } else {
            html += `<span class="move-half empty"></span>`;
        }

        html += `</div>`;
    }

    listEl.innerHTML = html;

    // Scroll the active ply into view
    const activeEl = listEl.querySelector('.move-half.active');
    if (activeEl) {
        activeEl.scrollIntoView({ block: 'nearest', behavior: 'smooth' });
    } else {
        listEl.scrollTop = listEl.scrollHeight;
    }
}

/** Formats a single half-move for display in the list. */
function formatMove(move) {
    if (!move) return '';
    if (move.castling) return move.castlingSide === 'kingside' ? 'O-O' : 'O-O-O';

    const icon = PIECES[move.color][move.pieceType] || '';
    let   s    = icon + '\u202f' + move.from + (move.capture ? '×' : '→') + move.to;

    if (move.promotion && move.promotionPiece) {
        s += '=' + move.promotionPiece[0];
    }
    if (move.enPassant) s += ' e.p.';
    if (move.checkmate) s += '#';
    else if (move.check) s += '+';

    return s;
}

/** Updates the header status bar, turn dots, and resign button. */
function renderStatus() {
    if (!gameData) return;

    const { status, currentTurn, winner, whitePlayer, blackPlayer } = gameData;

    // Header label
    const headerEl = document.getElementById('header-status');
    let label = '', cls = '';
    switch (status) {
        case 'IN_PROGRESS':
            label = (currentTurn === 'WHITE' ? '♕ ' + (whitePlayer || 'White')
                                             : '♛ ' + (blackPlayer || 'Black')) + "'s turn";
            cls = ''; break;
        case 'CHECK':
            label = (currentTurn === 'WHITE' ? (whitePlayer || 'White') : (blackPlayer || 'Black')) + ' is in CHECK!';
            cls = 'status-check'; break;
        case 'CHECKMATE':
            label = '♚ Checkmate — ' + winner + ' wins!';
            cls = 'status-over'; break;
        case 'STALEMATE':
            label = '🤝 Stalemate — Draw';
            cls = 'status-over'; break;
        case 'RESIGNED':
            label = winner + ' wins by resignation';
            cls = 'status-over'; break;
        case 'DRAW':
            label = '🤝 Draw';
            cls = 'status-over'; break;
    }
    headerEl.textContent = label;
    headerEl.className   = 'header-status ' + cls;

    // Player names
    document.getElementById('white-name').textContent = whitePlayer || 'White';
    document.getElementById('black-name').textContent = blackPlayer || 'Black';

    // Turn dots (only when live)
    const live = viewingMove === null;
    setVisible('white-turn-dot', live && currentTurn === 'WHITE' && !TERMINAL.includes(status));
    setVisible('black-turn-dot', live && currentTurn === 'BLACK' && !TERMINAL.includes(status));

    // Resign button
    setVisible('btn-resign', !TERMINAL.includes(status));
}

function updateNavControls() {
    if (!gameData) return;
    const total   = (gameData.moves || []).length;
    const current = viewingMove !== null ? viewingMove : total;

    document.getElementById('btn-back').disabled    = current <= 0;
    document.getElementById('btn-forward').disabled = current >= total;
    document.getElementById('move-pos').textContent = current + ' / ' + total;

    setVisible('history-banner', viewingMove !== null);
}

// ══════════════════════════════════════════════════════════
// PROMOTION MODAL
// ══════════════════════════════════════════════════════════

function showPromotionModal(color) {
    return new Promise(resolve => {
        promoResolve = resolve;
        ['QUEEN', 'ROOK', 'BISHOP', 'KNIGHT'].forEach(type => {
            const el = document.getElementById('promo-' + type);
            el.textContent  = PIECES[color][type];
            el.className    = 'promo-icon ' + (color === 'WHITE' ? 'piece-white' : 'piece-black');
        });
        document.getElementById('promotion-modal').classList.remove('hidden');
    });
}

function selectPromotion(piece) {
    document.getElementById('promotion-modal').classList.add('hidden');
    if (promoResolve) { promoResolve(piece); promoResolve = null; }
}

// Allow Escape to cancel promotion
document.addEventListener('keydown', e => {
    if (e.key === 'Escape' && !document.getElementById('promotion-modal').classList.contains('hidden')) {
        document.getElementById('promotion-modal').classList.add('hidden');
        if (promoResolve) { promoResolve(null); promoResolve = null; }
    }
});

// ══════════════════════════════════════════════════════════
// GAME OVER MODAL
// ══════════════════════════════════════════════════════════

function showGameOverModal() {
    const { status, winner, whitePlayer, blackPlayer } = gameData;
    let icon = '', title = '', msg = '';

    switch (status) {
        case 'CHECKMATE':
            icon  = winner === 'WHITE' ? '♔' : '♚';
            title = 'Checkmate!';
            msg   = (winner === 'WHITE' ? (whitePlayer || 'White') : (blackPlayer || 'Black')) + ' wins by checkmate!';
            break;
        case 'STALEMATE':
            icon = '🤝'; title = 'Stalemate!'; msg = 'The game is a draw by stalemate.';
            break;
        case 'RESIGNED':
            icon  = '🏳';
            title = 'Resignation';
            msg   = (winner === 'WHITE' ? (whitePlayer || 'White') : (blackPlayer || 'Black')) + ' wins by resignation.';
            break;
        case 'DRAW':
            icon = '🤝'; title = 'Draw'; msg = 'The game is a draw.';
            break;
    }

    document.getElementById('gameover-icon').textContent  = icon;
    document.getElementById('gameover-title').textContent = title;
    document.getElementById('gameover-msg').textContent   = msg;
    document.getElementById('gameover-modal').classList.remove('hidden');
}

function closeGameOver() {
    document.getElementById('gameover-modal').classList.add('hidden');
}

// ══════════════════════════════════════════════════════════
// UTILITIES
// ══════════════════════════════════════════════════════════

/** Convert column (0-7) + row (0-7) to algebraic notation ("a1"…"h8"). */
function posStr(col, row) {
    return String.fromCharCode(97 + col) + (row + 1);
}

/** Find the position of the given color's king on the board. */
function findKing(board, color) {
    return Object.keys(board).find(pos => {
        const p = board[pos];
        return p && p.type === 'KING' && p.color === color;
    }) || null;
}

/** Show/hide an element by id using the 'hidden' utility class. */
function setVisible(id, visible) {
    const el = document.getElementById(id);
    if (!el) return;
    if (visible) el.classList.remove('hidden');
    else         el.classList.add('hidden');
}

/** Display a temporary toast notification. */
let toastTimer;
function toast(message, isLong = false) {
    const el = document.getElementById('toast');
    el.textContent = message;
    el.classList.remove('hidden');
    el.classList.add('show');
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => {
        el.classList.remove('show');
        setTimeout(() => el.classList.add('hidden'), 300);
    }, isLong ? 4000 : 2500);
}

