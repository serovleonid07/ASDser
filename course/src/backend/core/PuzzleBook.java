package backend.core;

import backend.bot.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.effects.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

// Сборник задач. Все позиции проверены программой перебора: у каждой задачи есть решение,
// которое работает при любой защите соперника, и оно не находится за меньшее число ходов.
// Позиции записаны строками: '.' пусто, 'G' гусь, 'F' лиса, '#' клетки нет.
public class PuzzleBook {
    private static final Puzzle[] PUZZLES = {
        trap("Мат в 1 ход", 1, "##...##", "##...##", ".......", "GGGGGGG", "GGGGGGG", "##..G##", "##GGF##"),
        capture("Двойной удар", 2, "##...##", "##...##", "G.F.G.G", ".GGGGGG", "GGGG.G.", "##GG.##", "##..G##"),
        trap("Мат в 1 ход", 1, "##...##", "##...##", "GG..GGG", ".GG...G", ".GG.GGF", "##GG.##", "##...##"),
        capture("Двойной удар", 2, "##G..##", "##...##", "GG..G.G", "GG...GF", "..GGG.G", "##GG.##", "##...##"),
        trap("Мат в 2 хода", 2, "##...##", "##...##", ".......", "GGGGGGG", "GG.GGGG", "##GFG##", "##GG.##"),
        capture("Двойной удар", 2, "##...##", "##...##", ".F....G", "GGGGGG.", "GGG.GGG", "##GGG##", "##...##"),
        trap("Мат в 2 хода", 2, "##...##", "##...##", "G..G.G.", "G.G.G.G", "GGGGGGG", "##FG.##", "##G.G##"),
        capture("Тихий ход", 3, "##...##", "##G..##", "GG...G.", "GG.GFGG", "G.GGG.G", "##.GG##", "##G..##"),
        trap("Мат в 3 хода", 3, "##...##", "##...##", ".......", "GGGGGGG", "GGGGGGG", "##.GG##", "##GF.##"),
        capture("Тихий ход", 3, "##.G.##", "##...##", "..G....", "GG.GGGG", ".GGGGGG", "##F.G##", "##.G.##"),
        trap("Мат в 3 хода", 3, "##...##", "##G..##", "GGGG.GG", ".G.GG.G", "..GGGGF", "##.GG##", "##...##"),
        capture("Тихий ход", 3, "##...##", "##...##", "GFG.GGG", "GGGG.GG", "..GG...", "##..G##", "##G..##"),
    };

    // Задача за гусей: заприте лису за moves ходов.
    private static Puzzle trap(String title, int moves, String... rows) {
        String task = "Вы за гусей, ваш ход. Заприте лису за " + movesText(moves) + ". Лиса будет защищаться.";
        return new Puzzle(title, task, rows, true, moves, 0);
    }

    // Задача за лису: съешьте 2 гусей за moves ходов.
    private static Puzzle capture(String title, int moves, String... rows) {
        String task = "Вы за лису, ваш ход. Съешьте 2 гусей за " + movesText(moves) + ". Гуси будут защищаться.";
        return new Puzzle(title, task, rows, false, moves, 2);
    }

    // "1 ход", "2 хода", "3 хода".
    public static String movesText(int moves) {
        return moves == 1 ? "1 ход" : moves + " хода";
    }

    // Сколько всего задач.
    public static int count() {
        return PUZZLES.length;
    }

    // Задача по номеру (с нуля).
    public static Puzzle get(int index) {
        return PUZZLES[index];
    }
}
