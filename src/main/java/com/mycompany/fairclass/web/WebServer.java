
package com.mycompany.fairclass.web;

import com.mycompany.fairclass.app.QuizTimer;
import com.mycompany.fairclass.persistence.DataStore;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.Inet4Address;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.NetworkInterface;
import java.net.SocketException;
import java.util.Collections;
import java.util.concurrent.Executors;

public class WebServer {

    private final HttpServer server;
    private final int port;

    public WebServer(DataStore store, QuizTimer quizTimer, int port) throws IOException {
        this.port = port;
        this.server = HttpServer.create(new InetSocketAddress(port), 0);
        server.createContext("/api/", new FairClassApi(store, quizTimer).handler());
        server.createContext("/", new StaticFileHandler());
        server.setExecutor(Executors.newFixedThreadPool(8));
    }

    public void start() {
        server.start();
    }

    public void stop() {
        server.stop(0);
    }

    public String getLocalUrl() {
        return "http://localhost:" + port;
    }

   
    public String getNetworkUrl() {
        try {
            for (NetworkInterface ni : Collections.list(NetworkInterface.getNetworkInterfaces())) {
                if (!ni.isUp() || ni.isLoopback() || ni.isVirtual()) {
                    continue;
                }
                for (InetAddress address : Collections.list(ni.getInetAddresses())) {
                    if (address instanceof Inet4Address && address.isSiteLocalAddress()) {
                        return "http://" + address.getHostAddress() + ":" + port;
                    }
                }
            }
        } catch (SocketException e) {
          
        }
        return null;
    }
}