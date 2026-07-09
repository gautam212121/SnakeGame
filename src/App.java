import javax.swing.JFrame;
import javax.swing.SwingUtilities;

public class App {
    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            int boardWidth = 700;
            int boardHeight = 700;

            JFrame frame = new JFrame("Neon Snake");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);

            SnakeGame snakeGame = new SnakeGame(frame, boardWidth, boardHeight);
            frame.setContentPane(snakeGame);
            frame.pack();
            frame.setLocationRelativeTo(null);
            frame.setResizable(false);
            frame.setVisible(true);
            snakeGame.requestFocusInWindow();
        });
    }
}
