package frontend.effects;

import backend.bot.*;
import backend.core.*;
import backend.modes.*;
import frontend.achievements.*;
import frontend.graphics.*;
import frontend.sound.*;
import frontend.themes.*;
import frontend.ui.*;

import java.awt.Graphics2D;
import java.awt.image.BufferedImage;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

// Бегущие по фону зверьки: лиса, гусь, несколько гусей или целая стая. Координаты фона (ширина BG_W, высота 1000).
public class Runners {
    private static final double SIZE = 74;
    private final Random rnd = new Random();
    private final List<Runner> runners = new ArrayList<>();
    private double wait = 6 + Math.random() * 8;

    private static class Runner {
        boolean fox;
        double x, y, vx, phase, size;
    }

    void update(double dt) {
        for (int i = runners.size() - 1; i >= 0; i--) {
            Runner r = runners.get(i);
            r.x += r.vx * dt;
            r.phase += dt * 11 * Math.abs(r.vx) / 200.0;
            if (r.vx > 0 ? r.x > ThemeEffects.BG_W + 120 : r.x < -120) {
                runners.remove(i);
            }
        }
        if (runners.isEmpty()) {
            wait -= dt;
            if (wait <= 0) {
                spawn();
                wait = 14 + rnd.nextDouble() * 26;
            }
        }
    }

    private void spawn() {
        boolean right = rnd.nextBoolean();
        int kind = rnd.nextInt(6);          // 0 лиса, 1 гусь, 2 два-три гуся, 3 стая, 4 лиса за гусем, 5 гусь
        double base = 840 + rnd.nextDouble() * 90;
        double speed = 150 + rnd.nextDouble() * 80;
        double dir = right ? 1 : -1;
        double startX = right ? -100 : ThemeEffects.BG_W + 100;
        int n;
        switch (kind) {
            case 0: n = 1; break;
            case 2: n = 2 + rnd.nextInt(2); break;
            case 3: n = 5 + rnd.nextInt(3); break;
            case 4: n = 2; break;
            default: n = 1;
        }
        for (int i = 0; i < n; i++) {
            Runner r = new Runner();
            r.fox = kind == 0 || (kind == 4 && i == 1);
            r.size = SIZE * (kind == 3 ? 0.85 + rnd.nextDouble() * 0.2 : 1);
            double spread = kind == 3 ? 70 : 90;
            r.x = startX - dir * i * spread * (0.8 + rnd.nextDouble() * 0.4) - (kind == 4 && i == 1 ? 120 * dir : 0);
            r.y = base + (kind == 3 ? (rnd.nextDouble() - 0.5) * 70 : (i % 2) * 18);
            r.vx = dir * (speed * (0.92 + rnd.nextDouble() * 0.16) + (r.fox ? 25 : 0));
            r.phase = rnd.nextDouble() * 6;
            runners.add(r);
        }
    }

    // Рисуем в координатах фона.
    void paint(Graphics2D g, BufferedImage foxImg, BufferedImage gooseImg) {
        for (Runner r : runners) {
            BufferedImage img = r.fox ? foxImg : gooseImg;
            if (img == null) {
                continue;
            }
            double hop = Math.abs(Math.sin(r.phase)) * 16;
            double tilt = Math.sin(r.phase) * 0.08;
            double sz = r.size;
            double sc = sz / Math.max(img.getWidth(), img.getHeight());
            java.awt.geom.AffineTransform old = g.getTransform();
            // тень
            g.setColor(new java.awt.Color(0, 0, 0, 55));
            g.fill(new java.awt.geom.Ellipse2D.Double(r.x - sz * 0.4, r.y + sz * 0.45, sz * 0.8, sz * 0.14));
            g.translate(r.x, r.y - hop);
            g.rotate(tilt * (r.vx > 0 ? 1 : -1));
            g.scale(r.vx > 0 ? -sc : sc, sc);
            g.drawImage(img, -img.getWidth() / 2, -img.getHeight() / 2, null);
            g.setTransform(old);
        }
    }
}
