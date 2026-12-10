package frontend.ui;

import backend.core.*;
import backend.modes.*;

import java.awt.*;
import java.awt.event.*;
import javax.swing.*;

// Главное окно: сверху настройки и кнопки, в центре поле, внизу строка состояния.
public class GameWindow extends JFrame {
    private static final String[] MODES = {
            "Я за гусей, компьютер за лису",
            "Я за лису, компьютер за гусей",
            "Два игрока"
    };
    private static final String[] LEVELS = {"Лёгкий", "Средний", "Сложный"};
    private static final int[] LEVEL_DEPTH = {2, 4, 5};   // глубина поиска для каждого уровня

    private static final String RULES_TEXT =
            "ПРАВИЛА\n\n"
            + "Поле имеет форму креста (33 клетки). В начале 17 гусей стоят в нижних рядах,\n"
            + "лису игрок ставит в любую свободную клетку. Первыми ходят гуси.\n\n"
            + "Гусь: на одну свободную клетку вверх, вниз, влево или вправо.\n"
            + "Лиса: так же, плюс по диагонали. Если рядом гусь, а за ним свободная клетка,\n"
            + "лиса перепрыгивает его и съедает.\n\n"
            + "Лиса выигрывает, если на поле осталось 6 гусей или меньше.\n"
            + "Гуси выигрывают, если лиса заперта и не может ходить.\n"
            + "Если за 400 ходов никто не победил, ничья.\n\n"
            + "УПРАВЛЕНИЕ\n\n"
            + "Мышь: щёлкните по своей фишке, затем по подсвеченной клетке.\n"
            + "Клавиатура: стрелки двигают синюю рамку, Enter или пробел выбирают клетку,\n"
            + "Esc снимает выбор, N новая игра, U отмена хода, F1 правила.";

    private final GameController controller = new GameController();
    private final BoardPanel board;
    private final JLabel status = new JLabel(" ");
    private final JComboBox<String> modeBox = new JComboBox<>(MODES);
    private final JComboBox<String> levelBox = new JComboBox<>(LEVELS);
    private final JButton undoButton = new JButton("Отменить ход (U)");

    public GameWindow() {
        super("Лиса и гуси — облегчённая версия");
        setDefaultCloseOperation(EXIT_ON_CLOSE);

        board = new BoardPanel(controller, this::updateStatus);

        JButton newButton = new JButton("Новая игра (N)");
        JButton rulesButton = new JButton("Правила (F1)");
        newButton.addActionListener(e -> newGame());
        undoButton.addActionListener(e -> board.undo());
        rulesButton.addActionListener(e -> showRules());
        levelBox.setSelectedIndex(1);

        // Кнопки не берут фокус, чтобы стрелки и Enter всегда работали на поле.
        JComponent[] controls = {modeBox, levelBox, newButton, undoButton, rulesButton};
        JPanel top = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 6));
        for (JComponent c : controls) {
            c.setFocusable(false);
            top.add(c);
        }

        status.setBorder(BorderFactory.createEmptyBorder(6, 10, 6, 10));
        status.setFont(status.getFont().deriveFont(Font.BOLD, 14f));

        add(top, BorderLayout.NORTH);
        add(board, BorderLayout.CENTER);
        add(status, BorderLayout.SOUTH);

        bindWindowKey("N", this::newGame);
        bindWindowKey("U", board::undo);
        bindWindowKey("BACK_SPACE", board::undo);
        bindWindowKey("F1", this::showRules);

        pack();
        setMinimumSize(new Dimension(480, 520));
        setLocationRelativeTo(null);
        updateStatus();
        board.requestFocusInWindow();
    }

    private void bindWindowKey(String key, Runnable action) {
        JRootPane root = getRootPane();
        root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).put(KeyStroke.getKeyStroke(key), "do" + key);
        root.getActionMap().put("do" + key, new AbstractAction() {
            @Override
            public void actionPerformed(ActionEvent e) {
                action.run();
            }
        });
    }

    // Запускает партию с выбранными режимом и уровнем.
    private void newGame() {
        int mode = modeBox.getSelectedIndex();
        boolean geeseHuman = mode != 1;   // режим 1: за гусей компьютер
        boolean foxHuman = mode != 0;     // режим 0: за лису компьютер
        board.startNewGame(geeseHuman, foxHuman, LEVEL_DEPTH[levelBox.getSelectedIndex()]);
    }

    private void showRules() {
        JOptionPane.showMessageDialog(this, RULES_TEXT, "Правила и управление", JOptionPane.INFORMATION_MESSAGE);
        board.requestFocusInWindow();
    }

    // Обновляет строку состояния и доступность кнопки отмены.
    private void updateStatus() {
        GameState state = controller.getState();
        String text;
        int result = controller.getResult();
        if (result == GameRules.RESULT_FOX_WINS) {
            text = "Игра окончена: победила лиса. Нажмите N для новой игры.";
        } else if (result == GameRules.RESULT_GEESE_WIN) {
            text = "Игра окончена: гуси заперли лису и победили. Нажмите N для новой игры.";
        } else if (result == GameRules.RESULT_DRAW) {
            text = "Игра окончена: ничья. Нажмите N для новой игры.";
        } else if (board.isThinking()) {
            text = "Компьютер думает…";
        } else if (controller.needFoxPlacement()) {
            text = "Поставьте лису на любую свободную клетку";
        } else if (state.getCurrentPlayer() == GameRules.PLAYER_FOX) {
            text = "Ход лисы";
        } else {
            text = "Ход гусей";
        }
        status.setText(text + "   |   Гусей на поле: " + state.getGeeseCount()
                + "   |   Ходов: " + controller.getMoveCount());
        undoButton.setEnabled(!board.isThinking() && controller.canUndo());
    }
}
