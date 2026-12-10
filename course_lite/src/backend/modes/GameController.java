package backend.modes;

import backend.bot.*;
import backend.core.*;

// Контроллер игры: связывает правила (GameState), компьютерного игрока (AiPlayer) и интерфейс.
// Здесь нет графики, поэтому партию можно проверять и без окна.
// Интерфейс только вызывает методы этого класса и рисует то, что он вернул.
public class GameController {
    private GameState state;                           // текущее состояние партии
    private final AiPlayer ai = new AiPlayer();        // компьютерный игрок
    private final boolean[] isHuman = new boolean[2];  // isHuman[игрок]: true, если играет человек
    private int aiDepth = 4;                           // глубина поиска компьютера

    // Стек сыгранных ходов (нужен для отмены хода). Свой массив, готовые коллекции не используем.
    private final Move[] moveStack = new Move[GameRules.MAX_MOVES + 10];
    private int stackSize = 0;

    private int result = GameRules.RESULT_NONE;        // результат партии
    private int generation = 0;                        // номер партии, растёт при каждой новой игре
    private Move lastMove = null;                      // последний сделанный ход (для подсветки)
    private final MoveList tempMoves = new MoveList(); // рабочий список ходов

    public GameController() {
        newGame(true, false, 4);
    }

    // Начинает новую партию.
    // geeseHuman: true, если за гусей играет человек. foxHuman: true, если за лису играет человек.
    // depth: глубина поиска компьютера (чем больше, тем он сильнее, но медленнее).
    public void newGame(boolean geeseHuman, boolean foxHuman, int depth) {
        state = new GameState();
        generation++;
        isHuman[GameRules.PLAYER_GEESE] = geeseHuman;
        isHuman[GameRules.PLAYER_FOX] = foxHuman;
        aiDepth = depth;
        stackSize = 0;
        result = GameRules.RESULT_NONE;
        lastMove = null;
        ai.forgetHistory();
    }

    // ---------- Чей сейчас ход ----------

    // Кто сейчас действует: пока лису не поставили — игрок-лиса, потом по очереди.
    public int getActivePlayer() {
        if (!state.isFoxPlaced()) {
            return GameRules.PLAYER_FOX;
        }
        return state.getCurrentPlayer();
    }

    public boolean isGameOver() {
        return result != GameRules.RESULT_NONE;
    }

    // Сейчас ход человека?
    public boolean isHumanTurn() {
        return !isGameOver() && isHuman[getActivePlayer()];
    }

    // Сейчас ход компьютера?
    public boolean isComputerTurn() {
        return !isGameOver() && !isHuman[getActivePlayer()];
    }

    // Нужно ли сейчас выбрать стартовую клетку лисы?
    public boolean needFoxPlacement() {
        return !state.isFoxPlaced();
    }

    // ---------- Действия человека ----------

    // Ставит лису в клетку (row, col). Возвращает true, если получилось.
    public boolean tryPlaceFox(int row, int col) {
        if (!isHumanTurn() || state.isFoxPlaced()) {
            return false;
        }
        Board board = state.getBoard();
        if (!board.isInside(row, col) || board.get(row, col) != GameRules.EMPTY) {
            return false;
        }
        state.placeFox(row, col);
        updateResult();
        return true;
    }

    // Пытается сделать ход из (fromRow, fromCol) в (toRow, toCol).
    // Ход выполняется, только если он есть в списке допустимых. Возвращает true, если ход сделан.
    public boolean tryMove(int fromRow, int fromCol, int toRow, int toCol) {
        if (!isHumanTurn() || !state.isFoxPlaced()) {
            return false;
        }
        MoveGenerator.getMoves(state, tempMoves);
        for (int i = 0; i < tempMoves.size(); i++) {
            Move move = tempMoves.get(i);
            if (move.fromRow == fromRow && move.fromCol == fromCol
                    && move.toRow == toRow && move.toCol == toCol) {
                applyMove(move);
                return true;
            }
        }
        return false;
    }

    // Записывает в out все допустимые ходы фишки из клетки (row, col). Нужно для подсветки.
    public void getMovesFrom(int row, int col, MoveList out) {
        out.clear();
        if (isGameOver() || !state.isFoxPlaced()) {
            return;
        }
        MoveList all = new MoveList();
        MoveGenerator.getMoves(state, all);
        for (int i = 0; i < all.size(); i++) {
            Move move = all.get(i);
            if (move.fromRow == row && move.fromCol == col) {
                out.add(move);
            }
        }
    }

    // ---------- Действия компьютера ----------

    // План действия компьютера: либо стартовая клетка лисы, либо ход.
    public static class Plan {
        public final int foxRow;    // строка стартовой клетки лисы (если ставим лису), иначе -1
        public final int foxCol;    // столбец стартовой клетки лисы, иначе -1
        public final Move move;     // ход (если лиса уже стоит), иначе null
        private final int generation;   // номер партии, для которой считали (чтобы не применить к чужой)

        private Plan(int foxRow, int foxCol, Move move, int generation) {
            this.foxRow = foxRow;
            this.foxCol = foxCol;
            this.move = move;
            this.generation = generation;
        }
    }

    // Считает действие компьютера, но НЕ применяет его. Работает на копии позиции,
    // поэтому долгий поиск можно запускать в отдельном потоке, пока окно перерисовывается.
    public Plan planComputerStep() {
        if (!isComputerTurn()) {
            return null;
        }
        GameState copy = state.copy();
        if (!copy.isFoxPlaced()) {
            int[] cell = ai.chooseFoxStart(copy, Math.min(aiDepth, 4));
            return new Plan(cell[0], cell[1], null, generation);
        }
        Move move = ai.chooseMove(copy, aiDepth);
        return new Plan(-1, -1, move, generation);
    }

    // Применяет посчитанное действие. Возвращает false, если партия уже другая (нажали «Новая игра»
    // или отменили ход, пока компьютер думал) и действие применять нельзя.
    public boolean applyPlan(Plan plan) {
        if (plan == null || plan.generation != generation || !isComputerTurn()) {
            return false;
        }
        if (plan.move == null) {
            state.placeFox(plan.foxRow, plan.foxCol);
            updateResult();
        } else {
            applyMove(plan.move);
        }
        return true;
    }

    // Компьютер делает одно действие сразу (без отдельного потока). Нужно для проверок без окна.
    public void doComputerStep() {
        applyPlan(planComputerStep());
    }

    // ---------- Отмена хода ----------

    // Можно ли отменить ход? Против компьютера отменяются сразу два хода (свой и компьютера).
    public boolean canUndo() {
        boolean twoHumans = isHuman[0] && isHuman[1];
        if (twoHumans) {
            return stackSize >= 1;
        }
        return stackSize >= 2;
    }

    // Отменяет ход (или два хода против компьютера), пока снова не наступит ход человека.
    public void undo() {
        if (!canUndo()) {
            return;
        }
        generation++;   // старые планы компьютера больше не подходят
        do {
            stackSize--;
            state.undoMove(moveStack[stackSize]);
            updateResult();
        } while (stackSize > 0 && !isHumanTurn());
        lastMove = stackSize > 0 ? moveStack[stackSize - 1] : null;
    }

    // ---------- Служебные методы ----------

    // Выполняет ход: меняет состояние, кладёт ход в стек, запоминает позицию для компьютера.
    private void applyMove(Move move) {
        state.makeMove(move);
        moveStack[stackSize] = move;
        stackSize++;
        ai.remember(state);
        lastMove = move;
        updateResult();
    }

    // Пересчитывает результат партии.
    private void updateResult() {
        if (!state.isFoxPlaced()) {
            result = GameRules.RESULT_NONE;
            return;
        }
        MoveGenerator.getMoves(state, tempMoves);
        result = state.getResult(tempMoves);
    }

    // ---------- Данные для интерфейса ----------
    public GameState getState() { return state; }
    public int getResult() { return result; }
    public Move getLastMove() { return lastMove; }
    public int getMoveCount() { return stackSize; }
    public boolean isHuman(int player) { return isHuman[player]; }
}
