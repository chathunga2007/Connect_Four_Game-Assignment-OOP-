package lk.ijse.dep.service;

public class BoardImpl implements Board {

    private final Piece[][] pieces;
    private final BoardUI boardUI;

    public BoardImpl(BoardUI boardUI) {
        this.boardUI = boardUI;
        this.pieces = new Piece[NUM_OF_COLS][NUM_OF_ROWS];
        initializeBoard();
    }

    public Piece[][] getPieces() {
        return pieces;
    }

    private void initializeBoard() {
        for (int col = 0; col < NUM_OF_COLS; col++) {
            for (int row = 0; row < NUM_OF_ROWS; row++) {
                pieces[col][row] = Piece.EMPTY;
            }
        }
    }

    public Piece getPiece(int col, int row) {
        if (col < 0 || col >= NUM_OF_COLS || row < 0 || row >= NUM_OF_ROWS) {
            return Piece.EMPTY;
        }
        return pieces[col][row];
    }

    @Override
    public BoardUI getBoardUI() {
        return boardUI;
    }

    @Override
    public int findNextAvailableSpot(int col) {
        if (col < 0 || col >= NUM_OF_COLS) {
            return -1;
        }

        for (int row = 0; row < NUM_OF_ROWS; row++) {
            if (pieces[col][row] == Piece.EMPTY) {
                return row;
            }
        }
        return -1;
    }

    @Override
    public boolean isLegalMove(int col) {
        return (col >= 0 && col < NUM_OF_COLS && findNextAvailableSpot(col) != -1);
    }

    @Override
    public boolean existLegalMoves() {
        for (int col = 0; col < NUM_OF_COLS; col++) {
            if (isLegalMove(col)) {
                return true;
            }
        }
        return false;
    }

    @Override
    public void updateMove(int col, Piece move) {
        if (!isLegalMove(col)) return;

        int row = findNextAvailableSpot(col);
        pieces[col][row] = move;

        boardUI.update(col, move == Piece.BLUE);

        Winner winner = findWinner();
        if (winner != null) {
            boardUI.notifyWinner(winner);
        } else if (!existLegalMoves()) {
            boardUI.notifyWinner(new Winner(Piece.EMPTY));
        }
    }

    @Override
    public Winner findWinner() {
        Winner w;
        if ((w = checkHorizontalWin()) != null) return w;
        if ((w = checkVerticalWin()) != null) return w;
        return null;
    }

    private Winner checkHorizontalWin() {
        for (int row = 0; row < NUM_OF_ROWS; row++) {
            for (int col = 0; col <= NUM_OF_COLS - 4; col++) {
                Piece p = pieces[col][row];
                if (p == Piece.EMPTY) continue;

                if (pieces[col + 1][row] == p &&
                        pieces[col + 2][row] == p &&
                        pieces[col + 3][row] == p) {
                    return new Winner(p, col, row, col + 3, row);
                }
            }
        }
        return null;
    }

    private Winner checkVerticalWin() {
        for (int col = 0; col < NUM_OF_COLS; col++) {
            for (int row = 0; row <= NUM_OF_ROWS - 4; row++) {
                Piece p = pieces[col][row];
                if (p == Piece.EMPTY) continue;

                if (pieces[col][row + 1] == p &&
                        pieces[col][row + 2] == p &&
                        pieces[col][row + 3] == p) {
                    return new Winner(p, col, row, col, row + 3);
                }
            }
        }
        return null;
    }
}