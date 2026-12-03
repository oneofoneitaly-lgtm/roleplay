# 3. Architettura e stack

## Moduli

```
                 scirocca-api            (contratti, nessuna logica di gioco)
                  ▲        ▲
        incluso   │        │  compileOnly
          nel jar │        │
        scirocca-core ◄── scirocca-economy (depend: SciroccaCore)
        ├─ db            ◄── scirocca-phone     (prossimo)
        ├─ bank          ◄── scirocca-jobs      (prossimo)
        ├─ interaction   ◄── scirocca-city      (leggi, case)
        └─ module
```

Regole:
- un modulo esterno dipende **solo** da `scirocca-api`;
- Economy è un esempio completo: copia la sua struttura per i moduli nuovi;
- nessuna cartella vuota nel repository: un modulo si aggiunge quando ha codice vero.

## Avvio

1. `onEnable`: configurazione, registrazione dei moduli interni, API pubblicata nel ServicesManager.
2. Database: pool e schema su thread dedicati.
3. Schema pronto → `ModuleManager.markReady()` → attivazione in ordine di dipendenza.
4. Se il database non risponde il Core si disattiva: meglio fermi che con saldi inventati.

## Regole sui thread
- Query solo tramite `Database.query` / `Database.transaction`.
- Mondo, entità e inventari solo sul thread principale: usa `whenCompleteAsync(..., api.mainThread())`.
- Il progetto non è predisposto per Folia (usa lo scheduler classico di Bukkit).

## Dati

| Tabella | Contenuto |
|---|---|
| `sc_account` | un conto per cittadino più la tesoreria; saldi in centesimi (`BIGINT`) |
| `sc_transaction` | registro in sola aggiunta; la chiave primaria è l'id della richiesta |

Garanzie del trasferimento: unica transazione, addebito condizionato al saldo nella stessa
istruzione, id duplicato rifiutato, ordine fisso di aggiornamento dei conti e nuovo tentativo
in caso di deadlock. La tesoreria può andare in negativo perché è il punto di emissione della moneta.

Lo schema usa `CREATE TABLE IF NOT EXISTS`. Alla prima modifica di una tabella già in produzione
va aggiunto un sistema di migrazioni (per esempio Flyway).

## Stack consigliato

| Livello | Scelta | Nel progetto |
|---|---|---|
| Server | Paper 1.21.11 (Purpur facoltativo) | sì |
| Linguaggio | Java 21 | sì |
| Build | Gradle 9.9.3, Kotlin DSL, catalogo versioni | sì |
| Testi | Adventure + MiniMessage (inclusi in Paper) | sì |
| Pool | HikariCP 7.1.0 | sì |
| Database | MariaDB (driver 3.5.11) in produzione, SQLite per i test | sì |
| PostgreSQL | richiede un nuovo `Dialect` e il suo driver | no |
| Pacchetti | PacketEvents, quando servono entità solo-pacchetto o NPC | no |
| Cache e rete | Redis, quando ci sarà più di un server | no |
| Permessi | LuckPerms | consigliato |

**Perché non ci sono PacketEvents e Redis nel Core.** La Lente ottiene la visibilità individuale
con l'API di Paper; con un solo server Redis non ha nulla da sincronizzare. Entrambi vanno
aggiunti quando un modulo ne ha bisogno. Passando a più server servirà anche rivedere la cache
e le notifiche (oggi `BankTransferEvent` è locale).

**Librerie.** HikariCP e driver MariaDB sono dichiarati in `libraries:` di `plugin.yml`: il server
li scarica al primo avvio, quindi serve accesso a Internet. Il driver SQLite è quello incluso nel server.

## Passare a Minecraft 26.x

La 1.21.11 è la versione richiesta per questo progetto, ma Mojang è passata alla numerazione
per anno (26.1, 26.2, 26.3). Per migrare:
1. in `gradle/libs.versions.toml` aggiorna `paper` con le coordinate indicate nella documentazione Paper;
2. porta toolchain, `options.release` e workflow a **Java 25**;
3. aggiorna `api-version` nei due `plugin.yml`;
4. aggiorna il formato in `resource-pack/pack.mcmeta`;
5. prova tutto su un server separato prima di toccare quello vero.

## Aggiungere un modulo

```kotlin
// settings.gradle.kts
include("scirocca-phone")
```

```java
public final class PhonePlugin extends JavaPlugin {
    @Override
    public void onEnable() {
        SciroccaApi api = getServer().getServicesManager().load(SciroccaApi.class);
        api.interactions().registerProvider("scirocca:phone", 10, (viewer, target, card) -> {
            if (target instanceof InspectionTarget.OfEntity(var entity) && entity instanceof Player other) {
                card.action(Component.text("Aggiungi contatto"), menu -> {
                    menu.close();
                    viewer.sendMessage(Component.text("Contatto salvato: " + other.getName()));
                });
            }
        });
    }
}
```

In un modulo vero la registrazione va in `SciroccaModule.enable()` e la rimozione in `disable()`,
come in `MarketModule`. In `plugin.yml` serve `depend: [SciroccaCore]`.
Poi aggiungi il jar alla riga `cp` del workflow.
