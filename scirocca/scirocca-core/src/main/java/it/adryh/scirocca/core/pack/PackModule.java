package it.adryh.scirocca.core.pack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Distribuisce la resource pack inclusa nel jar con un piccolo server web e la propone a chi entra.
 * Si aggiunge alle altre pack (per esempio quella delle armi) senza sostituirle.
 */
public final class PackModule implements SciroccaModule, Listener {

    private static final String RESOURCE = "scirocca-pack.zip";
    private static final UUID PACK_ID = UUID.nameUUIDFromBytes(
            "scirocca:resource-pack".getBytes(StandardCharsets.UTF_8));

    private final City city;
    private HttpServer server;
    private ExecutorService executor;
    private String url;
    private byte[] hash;

    public PackModule(City city) {
        this.city = city;
    }

    @Override
    public String id() {
        return "pack";
    }

    @Override
    public void enable() {
        if (!city.settings().flag("pack.invio-automatico")) {
            city.plugin().getLogger().info("Invio automatico della resource pack disattivato in citta.yml.");
            return;
        }
        byte[] content = readPack();
        hash = Sha1.of(content);
        String path = "/scirocca-" + Sha1.hex(hash).substring(0, 8) + ".zip";
        int port = city.settings().number("pack.porta");
        String address = city.settings().text("pack.indirizzo").trim();
        try {
            server = HttpServer.create(new InetSocketAddress(port), 0);
        } catch (IOException e) {
            throw new UncheckedIOException("Porta " + port + " non disponibile per la resource pack", e);
        }
        executor = Executors.newFixedThreadPool(4, task -> {
            Thread thread = new Thread(task, "Scirocca-Pack");
            thread.setDaemon(true);
            return thread;
        });
        server.setExecutor(executor);
        server.createContext("/", exchange -> serve(exchange, path, content));
        server.start();
        url = "http://" + address + ":" + port + path;
        city.plugin().getLogger().info("Resource pack disponibile su " + url);
        if (address.equals("127.0.0.1") || address.equalsIgnoreCase("localhost")) {
            city.plugin().getLogger().warning(
                    "La pack arriva solo a chi gioca su questo PC: per gli altri cambia pack.indirizzo in citta.yml.");
        }
        Bukkit.getPluginManager().registerEvents(this, city.plugin());
        Bukkit.getOnlinePlayers().forEach(this::offer);
    }

    @Override
    public void disable() {
        HandlerList.unregisterAll(this);
        if (server != null) {
            server.stop(0);
            server = null;
        }
        if (executor != null) {
            executor.shutdownNow();
            executor = null;
        }
    }

    private byte[] readPack() {
        try (InputStream stream = city.plugin().getResource(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Resource pack assente dal jar: " + RESOURCE);
            }
            return stream.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Un solo file, in sola lettura: ogni altro percorso riceve 404. */
    private static void serve(HttpExchange exchange, String path, byte[] content) throws IOException {
        try (exchange) {
            String method = exchange.getRequestMethod();
            boolean head = method.equals("HEAD");
            if ((!method.equals("GET") && !head) || !exchange.getRequestURI().getPath().equals(path)) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            exchange.sendResponseHeaders(200, head ? -1 : content.length);
            if (!head) {
                try (OutputStream body = exchange.getResponseBody()) {
                    body.write(content);
                }
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        offer(event.getPlayer());
    }

    private void offer(Player player) {
        player.addResourcePack(PACK_ID, url, hash, "Resource pack di Scirocca: carte, ATM e icone",
                city.settings().flag("pack.obbligatoria"));
    }
}
