# 2. Meccaniche

Principio comune: **le informazioni stanno nel mondo, non in un baule**. Ogni sistema scrive
nello stesso registro bancario o negli stessi eventi, così le azioni di un giocatore hanno
conseguenze negli altri sistemi.

---

## 2.1 La Lente — interazione contestuale · *nel codice*

**Esperienza.** Ti accovacci, fai click destro a mano vuota su qualcuno: si apre una scheda
olografica con un anello di azioni. Guardi un pulsante e si illumina, clicchi e agisci.
La vede solo chi l'ha aperta.

**Tecnica.** `TextDisplay` per la grafica con interpolazione, `Interaction` per i click,
`setVisibleByDefault(false)` + `showEntity` per la visibilità individuale, ray trace sulle
hitbox per l'effetto hover. Ogni modulo aggiunge le proprie azioni con un `InspectionProvider`.

**Limiti reali.** Senza mod non esiste una GUI libera a schermo: il menu vive nel mondo,
a circa 2 blocchi, e si chiude se ti allontani.

## 2.2 Borsa Viva e filiere — economia dinamica · *base nel codice*

**Oggi.** Ogni vendita abbassa il prezzo di quella merce, il tempo lo fa risalire. Vendere in
blocco o a pezzi rende uguale, quindi non ci sono trucchi di frazionamento.

**Evoluzione.** La domanda nasce dal consumo: ristoranti, ospedali e cantieri dei giocatori
comprano materie prime. Lavori non lineari:
- **Logistica**: contratti con carico visibile (`ItemDisplay`), finestra di consegna, merce che si
  deteriora col caldo, percorsi rischiosi pagati meglio.
- **Rete elettrica**: guasti generati dal consumo reale dei quartieri; i tecnici li diagnosticano
  e li riparano, altrimenti si va in blackout.
- **Sicurezza informatica**: terminali in città con rompicapo di instradamento su pannelli olografici.
  È un minigioco di fantasia: chi attacca lascia tracce che un altro giocatore può seguire.

**Equilibrio.** La Borsa crea denaro. Prima del lancio servono i "pozzi": affitti, tasse,
bollette, riparazioni e commissioni.

## 2.3 SciroccaOS — lo smartphone · *progettato*

**Esperienza.** Tieni il telefono (oggetto con modello 3D tramite il componente `item_model`)
e premi il tasto di scambio mano: davanti a te si apre lo schermo olografico con le app.

| App | Funzione |
|---|---|
| **Onda** | social cittadino con post e foto scattate in gioco |
| **Banca** | saldo, movimenti, bonifici |
| **Corriere** | ordini che diventano contratti per i fattorini |
| **Chiamata** | taxi e soccorsi con posizione e navigazione su boss bar + freccia `ItemDisplay` |
| **Brezza** | moneta digitale di fantasia, quotata in base agli eventi cittadini |

**Tecnica.** Riusa il motore della Lente per lo schermo; per scrivere testo si usano i dialoghi
nativi di Paper (disponibili dalla 1.21.6, API da verificare sulla versione scelta). Notifiche
agganciate a `BankTransferEvent`.

## 2.4 La Redazione — fotografia e giornalismo d'inchiesta · *progettato*

**Esperienza.** Punti la fotocamera, scatti, ottieni una mappa-fotografia. La foto porta data,
luogo e persone inquadrate firmate dal server: vale come prova in un articolo o in un processo.

**Tecnica.** Il server ricostruisce l'immagine 128×128 lanciando raggi su uno `ChunkSnapshot`
fuori dal thread principale e la disegna con `MapRenderer`.

**Limiti reali.** Bassa risoluzione, palette delle mappe, persone rese come sagome colorate.
Il rendering costa: una coda con un limite di scatti al minuto è obbligatoria.

## 2.5 Triage — medicina con diagnosi · *progettato*

**Esperienza.** Un ferito non ha solo "meno cuori": ha una zona colpita, sintomi e parametri
vitali. Il medico usa strumenti sulla persona, legge i dati sull'ologramma, formula l'ipotesi,
sceglie il trattamento. Una diagnosi sbagliata fa perdere tempo e peggiora il quadro.

**Tecnica.** Macchina a stati per condizione (definite in file YAML), strumenti come provider
della Lente, cartella clinica nel database, accesso riservato al personale sanitario.

**Regole di gioco.** Condizioni semplificate e inventate, nessuna scena cruenta,
consenso richiesto per gli scenari lunghi.

## 2.6 Filo Rosso — criminalità, riciclaggio, reputazione invisibile · *progettato*

**Esperienza.** Il denaro ha una storia. I proventi illeciti restano "caldi" e per usarli vanno
fatti passare da attività credibili: un bar che incassa troppo attira l'attenzione.
La reputazione non è un numero a schermo: la deduci da come ti trattano PNG, banche e fazioni.

**Tecnica.** Un indice di rischio per conto calcolato sul registro (`sc_transaction`), con
propagazione ai conti collegati. La polizia consulta i flussi solo con un mandato approvato,
e ogni consultazione viene registrata.

## 2.7 Il Consiglio — leggi che cambiano il server · *progettato*

**Esperienza.** Candidature, comizi, voto in cabina. Il Consiglio approva leggi: aliquote,
coprifuoco, licenze, prezzo minimo di una merce, fondi all'ospedale. Ogni legge modifica un
parametro vero del gioco, con data di entrata in vigore e possibilità di referendum.

**Tecnica.** Catalogo chiuso di parametri modificabili con limiti minimi e massimi, voti
univoci per UUID, storico pubblico consultabile dallo sportello comunale.

## 2.8 Abitare — immobili personalizzabili · *progettato*

**Esperienza.** Compri o affitti, poi arredi con un editor in mondo: afferri un mobile, lo ruoti,
lo agganci alla griglia. L'affitto si paga da solo; la morosità porta allo sfratto con preavviso.

**Tecnica.** Mobili come `ItemDisplay` con modelli del resource pack, `Interaction` per usarli,
blocchi barriera per le collisioni, limite di entità per proprietà per proteggere le prestazioni.
