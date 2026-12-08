package studyspace;

import studyspace.controller.AdminController;
import studyspace.controller.AuthenticationController;
import studyspace.controller.BackendContext;
import studyspace.controller.Lifecycle;
import studyspace.controller.ReservationController;
import studyspace.controller.WaitlistController;
import studyspace.db.Database;
import studyspace.db.TestAccounts;
import studyspace.db.Transactions;
import studyspace.ui.LoginFrame;
import studyspace.ui.UiStyle;

import javax.swing.SwingUtilities;
import java.nio.file.Path;
import java.time.Clock;

/** 正式 SQLite 後端啟動流程（組員 C 初版，組員 E 完成整合）。 */
public final class SqliteLauncher {

    private SqliteLauncher() {
    }

    public static void launch(Path databasePath, Lifecycle lifecycle)
            throws Exception {

        // 1. Initialize SQLite database.
        Database db = new Database(databasePath);
        db.initialize();

        // 2. First run only: create the TEST ONLY demo accounts when the database has no account at all.
        if (TestAccounts.seedIfEmpty(db)) {
            System.out.println("First run: TEST ONLY accounts created in " + databasePath.toAbsolutePath());
        }

        // 3. Create shared backend context.
        Clock clock = Clock.systemDefaultZone();

        BackendContext context =
                new BackendContext(db, lifecycle, clock);

        // 4. Process expired records before login (C26).
        Transactions.write(db, c -> {
            lifecycle.processExpired(c, context.now());
            return null;
        });

        // 5. Initialize controllers.
        AuthenticationController authController =
                new AuthenticationController(db, lifecycle, clock);

        ReservationController reservationController =
                new ReservationController(context);

        WaitlistController waitlistController =
                new WaitlistController(context);

        AdminController adminController =
                new AdminController(context);

        // 6. Launch Swing UI.
        SwingUtilities.invokeLater(() -> {
            UiStyle.install();

            LoginFrame loginFrame = new LoginFrame(
                    authController,
                    waitlistController,
                    reservationController,
                    adminController
            );

            loginFrame.setVisible(true);
        });
    }
}
