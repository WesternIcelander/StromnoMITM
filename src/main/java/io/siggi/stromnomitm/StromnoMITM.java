package io.siggi.stromnomitm;

import com.google.gson.Gson;
import com.google.gson.JsonObject;
import io.siggi.http.HTTPRequest;
import io.siggi.http.HTTPServer;
import io.siggi.http.HTTPServerBuilder;
import io.siggi.iphelper.IP;
import io.siggi.processapi.ProcessAPI;
import io.siggi.simplewebsocket.SimpleWebsocket;
import io.siggi.simplewebsocket.WebSocketListener;
import io.siggi.simplewebsocket.WebSocketMessage;
import io.siggi.tools.io.IO;
import io.siggi.tools.io.ServerSocketHandler;

import java.io.FileReader;
import java.io.IOException;
import java.io.InputStream;
import java.net.ServerSocket;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Set;

public class StromnoMITM {

    public static void main(String[] args) {
        Config config;
        try (FileReader reader = new FileReader("config.json")) {
            config = new Gson().fromJson(reader, Config.class);
        } catch (Exception e) {
            config = new Config();
        }
        StromnoMITM stromnoMITM = new StromnoMITM(config);
        stromnoMITM.start();
        ProcessAPI.callOnTerminationSignal(stromnoMITM::stop);
    }

    public StromnoMITM(Config config) {
        this.config = config;
        for (String ipAddress : config.allowedIPs) {
            allowedIPs.add(IP.getIP(ipAddress));
        }
    }

    private ServerSocket serverSocket;
    private HTTPServer server;
    private final Config config;
    private final List<IP<?>> allowedIPs = new ArrayList<>();

    public boolean isAllowedIP(String ip) {
        try {
            IP checkIP = IP.getIP(ip);
            for (IP allowedIP : allowedIPs) {
                if (allowedIP.contains(checkIP)) return true;
            }
        } catch (IllegalArgumentException ignored) {
        }
        return false;
    }

    private final Set<SimpleWebsocket> sockets = new HashSet<>();

    private void start() {
        try {
            server = new HTTPServerBuilder().build();
            server.responderRegistry.register("/", this::handleRequest);

            serverSocket = new ServerSocket(config.port);
            new ServerSocketHandler(serverSocket, server::handle).start();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    private void stop() {
        try {
            serverSocket.close();
        } catch (Exception ignored) {
        }
        synchronized (sockets) {
            for (SimpleWebsocket socket : sockets) {
                try {
                    socket.close();
                } catch (Exception ignored) {
                }
            }
        }
    }

    private void handleRequest(HTTPRequest request) throws Exception {
        System.out.println(request.getIPAddress() + " -> " + request.method() + " " + request.path());

        if (request.path().equals("/")) {
            if (SimpleWebsocket.isWebsocketRequest(request)) {
                SimpleWebsocket socket = SimpleWebsocket.accept(request);
                synchronized (sockets) {
                    sockets.add(socket);
                    socket.addListener(new WebSocketListener() {
                        @Override
                        public void receivedMessage(SimpleWebsocket s, WebSocketMessage message) {
                        }

                        @Override
                        public void socketClosed(SimpleWebsocket s) {
                            synchronized (sockets) {
                                sockets.remove(socket);
                            }
                        }
                    });
                    socket.useNonBlockingMode(5000L);
                    socket.send(WebSocketMessage.create("{\"connected\":true}"));
                }
            } else {
                request.response.setContentType("text/plain; charset=utf-8");
                request.response.send("Connect to wss://" + config.host + "/ to receive data");
            }
            return;
        }

        if (request.path().equals("/stream")) {
            returnResource(request, "/stream.html", "text/html; charset=utf-8");
            return;
        }

        if (request.path().equals("/script.js")) {
            returnResource(request, "/script.js", "text/javascript");
            return;
        }

        if (request.path().equals("/style.css")) {
            returnResource(request, "/style.css", "text/css");
            return;
        }

        if (request.path().equals("/v1/api/stream")) {
            if (!allowedIPs.isEmpty() && !isAllowedIP(request.getIPAddress())) {
                return;
            }
            if (config.loginCode != null && !config.loginCode.isEmpty()) {
                String authorization = request.getHeader("Authorization");
                if (authorization == null || !authorization.startsWith("LoginCode ")) return;
                String code = authorization.substring(10);
                if (!code.equals(config.loginCode)) return;
            }

            request.response.setContentType("application/json");

            JsonObject object = new JsonObject();
            // all 5 properties are required even though the app only actually uses httpWrite
            object.addProperty("write", "wss://" + config.host + "/write/" + config.token);
            object.addProperty("listen", "wss://" + config.host + "/listen/" + config.token);
            object.addProperty("average", "wss://" + config.host + "/avg/" + config.token);
            object.addProperty("ramielToken", config.token);
            object.addProperty("httpWrite", "https://" + config.host + "/api/v1/data/" + config.token);

            request.response.send(object.toString());
            return;
        }

        if (request.path().equals("/api/v1/data/" + config.token)) {
            synchronized (sockets) {
                WebSocketMessage message = WebSocketMessage.create(request.postData());
                for (Iterator<SimpleWebsocket> iterator = sockets.iterator(); iterator.hasNext(); ) {
                    SimpleWebsocket socket = iterator.next();
                    try {
                        socket.send(message);
                    } catch (Exception e) {
                        try {
                            socket.close();
                        } catch (Exception ignored) {
                        }
                        iterator.remove();
                    }
                }
            }
            request.response.setHeader("200 OK");
            request.response.contentLength(0);
            request.response.sendHeaders();
            return;
        }
    }
    private void returnResource(HTTPRequest request, String path, String contentType) throws IOException {
        InputStream in = StromnoMITM.class.getResourceAsStream(path);
        request.response.setHeader("Content-Type", contentType);
        request.response.doNotCache();
        IO.copy(in, request.response, null);
    }
}
