package it.adryh.scirocca.core.pack;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import it.adryh.scirocca.api.module.SciroccaModule;
import it.adryh.scirocca.core.city.City;
import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.logging.Level;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.HandlerList;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;

/**
 * Distribuisce con un piccolo server web la resource pack inclusa nel jar e quelle messe in
 * {@code plugins/SciroccaCore/packs} (per esempio quella delle armi), e le propone a chi entra.
 * Le pack si sommano: nessuna sostituisce le altre.
 */
public final class PackModule implements SciroccaModule, Listener {

    private static final String RESOURCE = "scirocca-pack.zip";
    private static final String FOLDER = "packs";

    /** Un file servito: l'identificativo resta lo stesso anche quando il contenuto cambia. */
    private record Pack(UUID id, String path, byte[] content, byte[] hash) {

        static Pack of(String name, byte[] content) {
            byte[] hash = Sha1.of(content);
            UUID id = UUID.nameUUIDFromBytes(("scirocca:" + name).getBytes(StandardCharsets.UTF_8));
            // Nel percorso solo l'impronta: i nomi dei file possono contenere spazi o accenti.
            return new Pack(id, "/pack-" + Sha1.hex(hash).substring(0, 16) + ".zip", content, hash);
        }
    }

    private final City city;
    private final List<Pack> packs = new ArrayList<>();
    private HttpServer server;
    private ExecutorService executor;
    private String base;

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
        packs.clear();
        packs.add(Pack.of("resource-pack", readBundled()));
        readExtra();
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
        List<Pack> served = List.copyOf(packs);
        server.createContext("/", exchange -> serve(exchange, served));
        server.start();
        base = "http://" + address + ":" + port;
        served.forEach(pack -> city.plugin().getLogger().info(
                "Resource pack disponibile su " + base + pack.path()));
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

    private byte[] readBundled() {
        try (InputStream stream = city.plugin().getResource(RESOURCE)) {
            if (stream == null) {
                throw new IllegalStateException("Resource pack assente dal jar: " + RESOURCE);
            }
            return stream.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Le pack aggiuntive, in ordine di nome. Una illeggibile non ferma le altre. */
    private void readExtra() {
        File folder = new File(city.plugin().getDataFolder(), FOLDER);
        File[] files = folder.listFiles((directory, name) -> name.toLowerCase(Locale.ROOT).endsWith(".zip"));
        if (files == null) {
            return;
        }
        Arrays.sort(files);
        for (File file : files) {
            try {
                packs.add(Pack.of("extra:" + file.getName(), Files.readAllBytes(file.toPath())));
            } catch (IOException e) {
                city.plugin().getLogger().log(Level.WARNING, "Resource pack illeggibile: " + file, e);
            }
        }
    }

    /** Solo le pack caricate, in sola lettura: ogni altro percorso riceve 404. */
    private static void serve(HttpExchange exchange, List<Pack> packs) throws IOException {
        try (exchange) {
            String method = exchange.getRequestMethod();
            boolean head = method.equals("HEAD");
            String path = exchange.getRequestURI().getPath();
            Pack pack = packs.stream().filter(entry -> entry.path().equals(path)).findFirst().orElse(null);
            if ((!method.equals("GET") && !head) || pack == null) {
                exchange.sendResponseHeaders(404, -1);
                return;
            }
            exchange.getResponseHeaders().set("Content-Type", "application/zip");
            exchange.sendResponseHeaders(200, head ? -1 : pack.content().length);
            if (!head) {
                try (OutputStream body = exchange.getResponseBody()) {
                    body.write(pack.content());
                }
            }
        }
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent event) {
        offer(event.getPlayer());
    }

    private void offer(Player player) {
        boolean required = city.settings().flag("pack.obbligatoria");
        packs.forEach(pack -> player.addResourcePack(pack.id(), base + pack.path(), pack.hash(),
                "Resource pack di Scirocca: menu, armi e icone", required));
    }
}
