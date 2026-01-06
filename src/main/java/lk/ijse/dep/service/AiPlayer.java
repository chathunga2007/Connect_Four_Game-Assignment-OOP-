package lk.ijse.dep.service;

import java.util.ArrayList;
import java.util.Random;

public class AiPlayer extends Player {

    private static final int SIMULATIONS = 100; // Increase for stronger play if performance allows
    private static final double EXPLORATION_CONSTANT = Math.sqrt(2); // UCT exploration parameter (≈ √2)
    private final Random random;

    public AiPlayer(Board board) {
        super(board);
        this.random = new Random();
    }

    @Override
    public void movePiece(int col) {
        int aiCol = generateMove();
        if (board.isLegalMove(aiCol)) {
            board.updateMove(aiCol, Piece.GREEN);
        }
    }

    private int generateMove() {
        // Immediate tactical: play winning move if available
        Piece[][] live = copyBoard(board.getPieces());
        ArrayList<Integer> legal = getLegalMoves(live);
        for (int c : legal) {
            int r = findNextRow(live, c);
            if (r == -1) continue;
            live[c][r] = Piece.GREEN;
            boolean win = checkWinner(live, Piece.GREEN);
            live[c][r] = Piece.EMPTY;
            if (win) return c;
        }
        // Block opponent's immediate win if possible
        for (int c : legal) {
            int r = findNextRow(live, c);
            if (r == -1) continue;
            live[c][r] = Piece.BLUE;
            boolean oppWin = checkWinner(live, Piece.BLUE);
            live[c][r] = Piece.EMPTY;
            if (oppWin) return c;
        }

        // Root node: current player is AI (GREEN)
        Node rootNode = new Node(null, -1, copyBoard(board.getPieces()), Piece.GREEN);

        // MCTS loop: Selection → Expansion → Simulation → Backpropagation
        for (int i = 0; i < SIMULATIONS; i++) {
            // 1) Selection by UCT (ICT): wi/ni + C * sqrt(ln(N)/ni)
            Node selected = selection(rootNode);
            // 2) Expand one untried child
            Node expanded = expansion(selected);
            // 3) Heuristic playout to terminal (win/block/avoid traps, then center bias)
            double result = simulation(expanded);
            // 4) Backup: add result to wins from playerJustMoved perspective
            backpropagation(expanded, result);
        }

        // Choose the most visited child (robust child)
        return getBestMove(rootNode);
    }

    // 1) Selection: descend using UCT until a node that is not fully expanded or terminal
    private Node selection(Node node) {
        while (!node.isTerminal()) {
            if (!node.isFullyExpanded()) {
                return node;
            }
            node = node.selectBestChild(EXPLORATION_CONSTANT);
        }
        return node;
    }

    // 2) Expansion: expand one untried move
    private Node expansion(Node node) {
        if (node.isTerminal() || node.isFullyExpanded()) return node;

        int move = node.getUntriedMove();
        Piece[][] newState = copyBoard(node.boardState);
        // Apply move for the node's player; child will be opponent to move
        applyMove(newState, move, node.currentPlayer);
        Piece nextPlayer = (node.currentPlayer == Piece.GREEN) ? Piece.BLUE : Piece.GREEN;

        Node child = new Node(node, move, newState, nextPlayer);
        node.addChild(child);
        return child;
    }

    // 3) Simulation: play until terminal; prefer immediate win, then block, avoid giving opponent win, else center/random
    private double simulation(Node node) {
        Piece[][] simBoard = copyBoard(node.boardState);
        Piece currentPlayer = node.currentPlayer;

        while (!isGameOver(simBoard)) {
            ArrayList<Integer> legalMoves = getLegalMoves(simBoard);
            if (legalMoves.isEmpty()) break;

            int chosen = pickPlayoutMove(simBoard, legalMoves, currentPlayer);
            applyMove(simBoard, chosen, currentPlayer);
            currentPlayer = (currentPlayer == Piece.GREEN) ? Piece.BLUE : Piece.GREEN;
        }

        // Return from AI (GREEN) perspective: 1.0 win, 0.5 draw, 0.0 loss
        return evaluateBoard(simBoard);
    }

    // 4) Backpropagation: add result to each node as reward for playerJustMoved
    private void backpropagation(Node node, double resultFromGreen) {
        while (node != null) {
            node.visits++;
            double valueForPlayerJustMoved =
                    (node.playerJustMoved == Piece.GREEN) ? resultFromGreen : (1.0 - resultFromGreen);
            node.wins += valueForPlayerJustMoved;
            node = node.parent;
        }
    }

    // Choose child with max visit count
    private int getBestMove(Node rootNode) {
        if (rootNode.children.isEmpty()) {
            return generateRandomMove();
        }
        Node bestChild = null;
        int maxVisits = -1;
        for (Node child : rootNode.children) {
            if (child.visits > maxVisits) {
                maxVisits = child.visits;
                bestChild = child;
            }
        }
        return bestChild != null ? bestChild.move : generateRandomMove();
    }

    // Fallback random legal move
    private int generateRandomMove() {
        ArrayList<Integer> legalMoves = getLegalMoves(board.getPieces());
        if (!legalMoves.isEmpty()) {
            return legalMoves.get(random.nextInt(legalMoves.size()));
        }
        for (int c = 0; c < Board.NUM_OF_COLS; c++) {
            if (board.isLegalMove(c)) return c;
        }
        return 0;
    }

    // ===== Helpers =====

    private Piece[][] copyBoard(Piece[][] original) {
        // Board represented as [col][row]
        Piece[][] copy = new Piece[Board.NUM_OF_COLS][Board.NUM_OF_ROWS];
        for (int c = 0; c < Board.NUM_OF_COLS; c++) {
            for (int r = 0; r < Board.NUM_OF_ROWS; r++) {
                copy[c][r] = original[c][r];
            }
        }
        return copy;
    }

    private void applyMove(Piece[][] boardState, int col, Piece piece) {
        // Place at the lowest available row in the column
        for (int row = 0; row < Board.NUM_OF_ROWS; row++) {
            if (boardState[col][row] == Piece.EMPTY) {
                boardState[col][row] = piece;
                break;
            }
        }
    }

    private int findNextRow(Piece[][] boardState, int col) {
        for (int row = 0; row < Board.NUM_OF_ROWS; row++) {
            if (boardState[col][row] == Piece.EMPTY) return row;
        }
        return -1;
    }

    private ArrayList<Integer> getLegalMoves(Piece[][] boardState) {
        ArrayList<Integer> moves = new ArrayList<>();
        for (int col = 0; col < Board.NUM_OF_COLS; col++) {
            if (boardState[col][Board.NUM_OF_ROWS - 1] == Piece.EMPTY) {
                moves.add(col);
            }
        }
        return moves;
    }

    private boolean isGameOver(Piece[][] boardState) {
        return checkWinner(boardState, Piece.GREEN)
                || checkWinner(boardState, Piece.BLUE)
                || getLegalMoves(boardState).isEmpty();
    }

    private double evaluateBoard(Piece[][] boardState) {
        if (checkWinner(boardState, Piece.GREEN)) return 1.0; // AI wins
        if (checkWinner(boardState, Piece.BLUE)) return 0.0;  // Opponent wins
        return 0.5; // Draw
    }

    private boolean checkWinner(Piece[][] b, Piece p) {
        int R = Board.NUM_OF_ROWS, C = Board.NUM_OF_COLS;

        // Horizontal →
        for (int r = 0; r < R; r++) {
            int cnt = 0;
            for (int c = 0; c < C; c++) {
                cnt = (b[c][r] == p) ? cnt + 1 : 0;
                if (cnt >= 4) return true;
            }
        }

        // Vertical ↓
        for (int c = 0; c < C; c++) {
            int cnt = 0;
            for (int r = 0; r < R; r++) {
                cnt = (b[c][r] == p) ? cnt + 1 : 0;
                if (cnt >= 4) return true;
            }
        }

        return false;
    }

    // Heuristic rollout: win if possible, block opponent, avoid giving immediate win, prefer center, else random
    private int pickPlayoutMove(Piece[][] boardState, ArrayList<Integer> legal, Piece currentPlayer) {
        Piece opponent = (currentPlayer == Piece.GREEN) ? Piece.BLUE : Piece.GREEN;

        // 1) Immediate win
        for (int col : legal) {
            int row = findNextRow(boardState, col);
            if (row == -1) continue;
            boardState[col][row] = currentPlayer;
            boolean win = checkWinner(boardState, currentPlayer);
            boardState[col][row] = Piece.EMPTY;
            if (win) return col;
        }

        // 2) Block opponent's immediate win
        for (int col : legal) {
            int row = findNextRow(boardState, col);
            if (row == -1) continue;
            boardState[col][row] = opponent;
            boolean oppWin = checkWinner(boardState, opponent);
            boardState[col][row] = Piece.EMPTY;
            if (oppWin) return col;
        }

        // 3) Avoid giving opponent an immediate win on next move
        ArrayList<Integer> safe = new ArrayList<>();
        for (int col : legal) {
            int row = findNextRow(boardState, col);
            if (row == -1) continue;
            boardState[col][row] = currentPlayer;
            boolean opponentHasWinNext = false;
            ArrayList<Integer> oppLegal = getLegalMoves(boardState);
            for (int oc : oppLegal) {
                int or = findNextRow(boardState, oc);
                if (or == -1) continue;
                boardState[oc][or] = opponent;
                if (checkWinner(boardState, opponent)) {
                    opponentHasWinNext = true;
                    boardState[oc][or] = Piece.EMPTY;
                    break;
                }
                boardState[oc][or] = Piece.EMPTY;
            }
            boardState[col][row] = Piece.EMPTY;
            if (!opponentHasWinNext) safe.add(col);
        }
        if (!safe.isEmpty()) {
            // Prefer center among safe moves
            int center = Board.NUM_OF_COLS / 2;
            int best = safe.get(0);
            int bestDist = Math.abs(best - center);
            for (int c : safe) {
                int d = Math.abs(c - center);
                if (d < bestDist) { bestDist = d; best = c; }
            }
            return best;
        }

        // 4) Prefer center among all legal moves
        int center = Board.NUM_OF_COLS / 2;
        int best = legal.get(0);
        int bestDist = Math.abs(best - center);
        for (int c : legal) {
            int d = Math.abs(c - center);
            if (d < bestDist) { bestDist = d; best = c; }
        }
        return best;
    }

    // ===== Node for MCTS tree =====
    private class Node {
        Node parent;
        ArrayList<Node> children = new ArrayList<>();
        int move;
        Piece[][] boardState;
        Piece currentPlayer;
        Piece playerJustMoved;
        int visits = 0;
        double wins = 0.0;
        ArrayList<Integer> untriedMoves;

        Node(Node parent, int move, Piece[][] boardState, Piece currentPlayer) {
            this.parent = parent;
            this.move = move;
            this.boardState = boardState;
            this.currentPlayer = currentPlayer;
            // The player who just moved is the opposite of currentPlayer
            this.playerJustMoved = (currentPlayer == Piece.GREEN) ? Piece.BLUE : Piece.GREEN;
            this.untriedMoves = getLegalMoves(boardState);
        }

        boolean isFullyExpanded() {

            return untriedMoves.isEmpty();
        }

        boolean isTerminal() {

            return isGameOver(boardState);
        }

        int getUntriedMove() {

            int idx = random.nextInt(untriedMoves.size());
            return untriedMoves.remove(idx);

        }

        void addChild(Node child) {

            children.add(child);
        }

        Node selectBestChild(double c) {
            Node best = null;
            double bestScore = Double.NEGATIVE_INFINITY;
            double parentVisits = Math.max(1.0, this.visits);

            for (Node child : children) {
                double exploitation;
                double exploration;
                if (child.visits == 0) {
                    exploitation = 0.0;
                    exploration = Double.POSITIVE_INFINITY; // force exploring unvisited child
                } else {
                    exploitation = child.wins / (double) child.visits;
                    exploration = c * Math.sqrt(Math.log(parentVisits) / (double) child.visits);
                }
                double uct = exploitation + exploration;
                if (uct > bestScore) {
                    bestScore = uct;
                    best = child;
                }
            }
            return best != null ? best : children.get(0);
        }
    }
}