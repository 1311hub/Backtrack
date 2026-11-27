package com.backtrack.ui;

import java.awt.GraphicsEnvironment;
import java.nio.file.Path;
import java.nio.file.Paths;

/**
 * Entry point for BACKTRACK. Launches the Java Swing visual interface by default,
 * or the menu-driven console interface when {@code --cli} is passed.
 */
public class Main {
    public static void main(String[] args) {
        boolean cliMode = false;
        Path initialRepo = null;

        for (String arg : args) {
            if ("--cli".equalsIgnoreCase(arg)) {
                cliMode = true;
            } else if (!arg.startsWith("-")) {
                initialRepo = Paths.get(arg);
            }
        }

        if (cliMode || GraphicsEnvironment.isHeadless()) {
            new BacktrackCliApp().run(initialRepo);
        } else {
            BacktrackSwingApp.launch(initialRepo);
        }
    }
}
