package frontend.ui;

import backend.core.*;
import backend.modes.*;
import frontend.graphics.*;

import java.awt.*;
import java.awt.event.*;
import java.awt.image.BufferedImage;
import javax.swing.*;

// Игровое поле: рисует крест 7x7, фигуры и подсветки, принимает мышь и клавиатуру.
// Мышь: щёлкнуть по своей фишке, затем по подсвеченной клетке. Лису в начале ставят щелчком по пустой клетке.
// Клавиатура: стрелки двигают рамку, Enter или пробел = щелчок по клетке под рамкой, Esc снимает выбор.
public class BoardPanel extends JPanel {
    private static final Color BACKGROUND = new Color(0x2B3A2F);
    private static final Color CELL_LIGHT = new Color(0xEBDDB8);
    private static final Color CELL_DARK = new Color(0xD8C592);
    private static final Color GRID = new Color(0x8A7A4F);

    private final GameController controller;
    private final PieceImages images = new PieceImages();
    private final MoveList targets = new MoveList();   // ходы выбранной фишки (для подсветки)
    private final Runnable onChange;                   // вызывается, когда изменился статус партии

    private int selectedRow = -1;   // выбранная фишка, -1 если ничего не выбрано
    private int selectedCol = -1;
    private int cursorRow = 3;      // рамка клавиатурного выбора
    private int cursorCol = 3;
    private boolean thinking = false;   // компьютер сейчас думает

    // Размеры, пересчитываются при каждой отрисовке: клетка и смещение поля.
    private int cell = 60;
    private int offsetX = 0;
    private int offsetY = 0;

    public BoardPanel(GameController controller, Runnable onChange) {
        this.controller = controller;
        this.onChange = onChange;
        setPreferredSize(new Dimension(630, 630));
        setBackground(BACKGROUND);
        setFocusable(true);

        addMouseListener(new MouseAdapter() {
            @Override
            public void mousePressed(MouseEvent e) {
                requestFocusInWindow();
                int col = (e.getX() - offsetX) / cell;
                int row = (e.getY() - offsetY) / cell;
                if (e.getX() < offsetX || e.getY() < offsetY) {
                    return;
                }
                cursorRow = Math.max(0, Math.min(GameRules.BOARD_SIZE - 1, row));
                cursorCol = Math.max(0, Math.min(GameRules.BOARD_SIZE - 1, col));
                activate(row, col);
            }
        });
        setupKeys();
    }

    // ---------- Клавиатура ----------

    private void setupKeys() {
        bindKey("UP", () -> moveCursor(-1, 0));
        bindKey("DOWN", () -> moveCursor(1, 0));
        bindKey("LEFT", () -> moveCursor(0, -1));
        bindKey("RIGHT", () -> moveCursor(0, 1));
        bindKey("ENTER", () -> activate(cursorRow, cursorCol));
        bindKey("SPACE", () -> activate(cursorRow, cursorCol));
        bindKey("ESCAPE", this::clearSelection);
    }

    private void bindKey(String key, Runnable action) {
        getInputMap(WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), key);
        getActionMap().put(key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    // Двигает рамку на одну клетку; клетки вне креста перепрыгивает.
    private void moveCursor(int dRow, int dCol) {
        Board board = controller.getState().getBoard();
        int row = cursorRow + dRow;
        int col = cursorCol + dCol;
        while (row >= 0 && row < GameRules.BOARD_SIZE && col >= 0 && col < GameRules.BOARD_SIZE) {
            if (board.isInside(row, col)) {
                cursorRow = row;
                cursorCol = col;
                repaint();
                return;
            }
            row += dRow;
            col += dCol;
        }
    }

    // ---------- Действия игрока ----------

    // Обрабатывает выбор клетки (щелчок мышью или Enter). Одна логика и для мыши, и для клавиатуры.
    private void activate(int row, int col) {
        if (thinking || !controller.isHumanTurn() || !controller.getState().getBoard().isInside(row, col)) {
            return;
        }
        GameState state = controller.getState();
        // 1) Старт партии: ставим лису.
        if (controller.needFoxPlacement()) {
            if (controller.tryPlaceFox(row, col)) {
                afterAction();
            }
            return;
        }
        // 2) Фишка уже выбрана: пробуем сходить на эту клетку.
        if (selectedRow >= 0 && controller.tryMove(selectedRow, selectedCol, row, col)) {
            clearSelection();
            afterAction();
            return;
        }
        // 3) Иначе выбираем свою фишку (повторный щелчок снимает выбор).
        int piece = state.getBoard().get(row, col);
        boolean own = (piece == GameRules.FOX && state.getCurrentPlayer() == GameRules.PLAYER_FOX)
                || (piece == GameRules.GOOSE && state.getCurrentPlayer() == GameRules.PLAYER_GEESE);
        if (own && !(row == selectedRow && col == selectedCol)) {
            controller.getMovesFrom(row, col, targets);
            if (targets.size() > 0) {
                selectedRow = row;
                selectedCol = col;
                repaint();
                return;
            }
        }
        clearSelection();
    }

    public void clearSelection() {
        selectedRow = -1;
        selectedCol = -1;
        targets.clear();
        repaint();
    }

    // После хода: перерисовать, обновить статус и, если нужно, запустить компьютер.
    private void afterAction() {
        repaint();
        onChange.run();
        startComputerIfNeeded();
    }

    // Начинает новую партию и сбрасывает выбор.
    public void startNewGame(boolean geeseHuman, boolean foxHuman, int depth) {
        controller.newGame(geeseHuman, foxHuman, depth);
        clearSelection();
        cursorRow = 3;
        cursorCol = 3;
        afterAction();
    }

    // Отменяет ход (или два хода против компьютера).
    public void undo() {
        if (thinking || !controller.canUndo()) {
            return;
        }
        controller.undo();
        clearSelection();
        afterAction();
    }

    public boolean isThinking() {
        return thinking;
    }

    // ---------- Компьютер ----------

    // Если сейчас ход компьютера, считает его в фоновом потоке, чтобы окно не зависало.
    private void startComputerIfNeeded() {
        if (thinking || !controller.isComputerTurn()) {
            return;
        }
        thinking = true;
        onChange.run();
        SwingWorker<GameController.Plan, Void> worker = new SwingWorker<>() {
            @Override
            protected GameController.Plan doInBackground() throws Exception {
                long start = System.currentTimeMillis();
                GameController.Plan plan = controller.planComputerStep();
                long left = 350 - (System.currentTimeMillis() - start);   // небольшая пауза, чтобы ход был заметен
                if (left > 0) {
                    Thread.sleep(left);
                }
                return plan;
            }

            @Override
            protected void done() {
                thinking = false;
                try {
                    controller.applyPlan(get());
                } catch (Exception ignored) {
                    // поиск прерван: просто ничего не делаем
                }
                afterAction();
            }
        };
        worker.execute();
    }

    // ---------- Рисование ----------

    @Override
    protected void paintComponent(Graphics g0) {
        super.paintComponent(g0);
        Graphics2D g = (Graphics2D) g0;
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);

        int size = Math.min(getWidth(), getHeight());
        cell = Math.max(20, (size - 44) / GameRules.BOARD_SIZE);   // по краям место под подписи клеток
        offsetX = (getWidth() - cell * GameRules.BOARD_SIZE) / 2;
        offsetY = (getHeight() - cell * GameRules.BOARD_SIZE) / 2;

        GameState state = controller.getState();
        Board board = state.getBoard();
        Move last = controller.getLastMove();

        // Клетки и линии (диагонали показывают, что лиса ходит по диагонали).
        for (int row = 0; row < GameRules.BOARD_SIZE; row++) {
            for (int col = 0; col < GameRules.BOARD_SIZE; col++) {
                if (!board.isInside(row, col)) {
                    continue;
                }
                int x = offsetX + col * cell;
                int y = offsetY + row * cell;
                g.setColor((row + col) % 2 == 0 ? CELL_LIGHT : CELL_DARK);
                g.fillRect(x, y, cell, cell);
                if (last != null && ((row == last.fromRow && col == last.fromCol)
                        || (row == last.toRow && col == last.toCol))) {
                    g.setColor(new Color(255, 170, 40, 110));
                    g.fillRect(x, y, cell, cell);
                }
                g.setColor(GRID);
                g.setStroke(new BasicStroke(1f));
                g.drawRect(x, y, cell, cell);
                g.setColor(new Color(138, 122, 79, 70));
                g.drawLine(x, y, x + cell, y + cell);
                g.drawLine(x + cell, y, x, y + cell);
            }
        }

        // Подписи клеток (a-g, 1-7), как на шахматной доске.
        g.setColor(new Color(230, 230, 210));
        g.setFont(getFont().deriveFont(Font.PLAIN, 12f));
        for (int i = 0; i < GameRules.BOARD_SIZE; i++) {
            g.drawString(String.valueOf((char) ('a' + i)), offsetX + i * cell + cell / 2 - 3,
                    offsetY + GameRules.BOARD_SIZE * cell + 14);
            g.drawString(String.valueOf(GameRules.BOARD_SIZE - i), offsetX - 14, offsetY + i * cell + cell / 2 + 4);
        }

        // Подсветка выбранной фишки и клеток, куда можно сходить.
        if (selectedRow >= 0) {
            g.setColor(new Color(255, 215, 0, 150));
            g.fillRect(offsetX + selectedCol * cell, offsetY + selectedRow * cell, cell, cell);
            for (int i = 0; i < targets.size(); i++) {
                Move m = targets.get(i);
                int cx = offsetX + m.toCol * cell + cell / 2;
                int cy = offsetY + m.toRow * cell + cell / 2;
                int r = cell / 5;
                if (m.isCapture()) {
                    g.setColor(new Color(220, 50, 50, 200));
                } else {
                    g.setColor(new Color(40, 160, 70, 200));
                }
                g.fillOval(cx - r, cy - r, 2 * r, 2 * r);
            }
        }

        // Фигуры.
        for (int row = 0; row < GameRules.BOARD_SIZE; row++) {
            for (int col = 0; col < GameRules.BOARD_SIZE; col++) {
                if (!board.isInside(row, col)) {
                    continue;
                }
                int piece = board.get(row, col);
                if (piece == GameRules.FOX || piece == GameRules.GOOSE) {
                    drawPiece(g, piece, offsetX + col * cell, offsetY + row * cell);
                }
            }
        }

        // Рамка клавиатурного выбора.
        if (board.isInside(cursorRow, cursorCol)) {
            g.setColor(new Color(40, 110, 220));
            g.setStroke(new BasicStroke(3f));
            g.drawRect(offsetX + cursorCol * cell + 2, offsetY + cursorRow * cell + 2, cell - 4, cell - 4);
        }
    }

    // Рисует одну фишку: картинку, а если её нет, то цветной кружок.
    private void drawPiece(Graphics2D g, int piece, int x, int y) {
        int pad = cell / 10;
        int size = cell - 2 * pad;
        BufferedImage image = piece == GameRules.FOX ? images.getFox(size) : images.getGoose(size);
        if (image != null) {
            g.drawImage(image, x + pad, y + pad, null);
            return;
        }
        g.setColor(piece == GameRules.FOX ? new Color(0xD2691E) : Color.WHITE);
        g.fillOval(x + pad, y + pad, size, size);
        g.setColor(Color.DARK_GRAY);
        g.setStroke(new BasicStroke(2f));
        g.drawOval(x + pad, y + pad, size, size);
    }
}
