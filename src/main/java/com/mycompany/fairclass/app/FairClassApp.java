package com.mycompany.fairclass.app;
import com.mycompany.fairclass.persistence.DataStore;
import com.mycompany.fairclass.persistence.SampleData;
import com.mycompany.fairclass.web.WebServer;
import java.awt.Desktop;
import java.io.IOException;
import java.net.URI;

public class FairClassApp {

    public static final int PORT = 8080;

    public static void main(String[] args) {
        DataStore store = DataStore.getInstance();
        try {
            if (!store.load()) {
                SampleData.load(store);
                store.save();
            }
        } catch (IOException e) {
            System.err.println("Could not read " + store.getDataFile() + ": " + e.getMessage());
            System.err.println("Delete the file to start again with demo data.");
            return;
        }

        QuizTimer quizTimer = new QuizTimer(store);
        quizTimer.scheduleAllPublished();

        // if 8080 is busy (for example FairClass is already running), try the next ports
        WebServer server = null;
        for (int port = PORT; port < PORT + 10 && server == null; port++) {
            try {
                server = new WebServer(store, quizTimer, port);
            } catch (IOException e) {
                System.err.println("Port " + port + " is busy, trying " + (port + 1) + " ...");
            }
        }
        if (server == null) {
            System.err.println("Could not start the server: ports " + PORT + "-" + (PORT + 9) + " are busy.");
            System.err.println("Is FairClass already running? Stop it (red square in NetBeans) and run again.");
            return;
        }
        server.start();
        System.out.println("==============================================");
        System.out.println(" FairClass is running");
        System.out.println(" Open on this computer:  " + server.getLocalUrl());
        String networkUrl = server.getNetworkUrl();
        if (networkUrl != null) {
            System.out.println(" Students on the same Wi-Fi: " + networkUrl);
        }
        System.out.println(" Demo password for every account: " + SampleData.DEMO_PASSWORD);
        System.out.println(" Stop the program to shut the server down.");
        System.out.println("==============================================");
        openBrowser(server.getLocalUrl());
    }

    private static void openBrowser(String url) {
        try {
            if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.BROWSE)) {
                Desktop.getDesktop().browse(URI.create(url));
                return;
            }
        } catch (IOException | UnsupportedOperationException | SecurityException e) {
        }
        String os = System.getProperty("os.name").toLowerCase();
        String[] command = os.contains("win") ? new String[] {"rundll32", "url.dll,FileProtocolHandler", url}
                : os.contains("mac") ? new String[] {"open", url}
                : new String[] {"xdg-open", url};
        try {
            new ProcessBuilder(command).start();
        } catch (IOException e) {
            System.out.println(" Could not open the browser. Open this address yourself: " + url);
        }
    }
}