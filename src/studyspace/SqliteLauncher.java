
package studyspace;

import studyspace.controller.AuthenticationController;
import studyspace.controller.BackendContext;
import studyspace.controller.Lifecycle;
import studyspace.controller.ReservationController;
import studyspace.controller.WaitlistController;
import studyspace.db.Database;
import studyspace.db.Transactions;
import studyspace.ui.LoginFrame;
import studyspace.ui.UiStyle;

import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.time.Clock;

public final class SqliteLauncher {

    private SqliteLauncher() {
    }

    public static void launch(Path databasePath, Lifecycle lifecycle)
            throws Exception {

        // 1. Initialize SQLite database.
        Database db = new Database(databasePath);
        db.initialize();

        // 2. Create shared backend context.
        Clock clock = Clock.systemDefaultZone();

        BackendContext context =
                new BackendContext(db, lifecycle, clock);

        // 3. Process expired records before login.
        Transactions.write(db, c -> {
            lifecycle.processExpired(c, context.now());
            return null;
        });

        // 4. Initialize controllers.
        AuthenticationController authController =
                new AuthenticationController(db, lifecycle, clock);

        ReservationController reservationController =
                new ReservationController(context);

        WaitlistController waitlistController =
                new WaitlistController(context);

        // 5. Launch Swing UI.
        SwingUtilities.invokeLater(() -> {
            UiStyle.install();

            LoginFrame loginFrame = new LoginFrame(
                    authController,
                    waitlistController,
                    reservationController
            );

            loginFrame.setVisible(true);
        });
    }
}
