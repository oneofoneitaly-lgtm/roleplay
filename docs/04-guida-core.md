# 4. Guida al Core

## Gesti e comandi

| Azione | Risultato |
|---|---|
| Accovacciato + click destro a mano vuota su un giocatore | scheda persona: Saluta, Paga |
| Stesso gesto su una cornice | scheda dell'oggetto esposto |
| Stesso gesto su Magnetite | sportello: Saldo, Movimenti |
| `/ispeziona` | come il gesto, su ciò che guardi (entro 5 blocchi) |
| `/banca`, `/banca movimenti` | saldo e ultimi 5 movimenti |
| `/banca paga <nome> <importo> [causale]` | bonifico, anche a chi è offline |
| `/mercato`, `/vendi` | prezzi e vendita della pila in mano |
| `/scirocca` (solo op) | versione e stato dei moduli |

Click sinistro e destro sui pulsanti fanno la stessa cosa.

## Permessi

`scirocca.interazione`, `scirocca.banca`, `scirocca.mercato` (tutti attivi di default),
`scirocca.admin` (op).

## Configurazione

- `plugins/SciroccaCore/config.yml`: database, moduli, banca, menu, icone.
- `plugins/SciroccaCore/messages.yml`: tutti i testi del Core.
- `plugins/SciroccaEconomy/config.yml`: merci, elasticità, recupero.
- `plugins/SciroccaEconomy/market.yml`: andamento dei prezzi, generato dal plugin.

Le modifiche si applicano al riavvio. Evita `/reload`.

## Il percorso di un pagamento

1. La Lente chiama il provider della banca, che aggiunge **Paga**.
2. Alla scheda di conferma nasce una `TransferRequest` con id univoco.
3. Al click si ricontrolla la distanza, poi `BankService.transfer` lavora sul thread del database.
4. Registro, addebito e accredito stanno in un'unica transazione.
5. Si torna sul thread principale: messaggio al mittente, `BankTransferEvent`, notifica al destinatario.

## Limiti noti

- Il menu rende meglio a 2–3 blocchi dal bersaglio: più vicino, il corpo della persona può
  coprire in parte i pulsanti.
- I menu sono pensati per spettatori in piedi a distanza ravvicinata: in spazi molto stretti
  i testi si vedono attraverso i muri ma i pulsanti potrebbero risultare coperti da blocchi.
- La disposizione è calcolata sulla lunghezza dei testi: dopo modifiche a `messages.yml`
  controlla in gioco che le etichette lunghe non si sovrappongano.
- Se il server si ferma nell'istante di una vendita e il database non risponde, la merce può
  richiedere un rimborso manuale (cerca `RIMBORSO MANUALE` nel log).
- Il registro non ha ancora comandi amministrativi: si consulta dal database.
