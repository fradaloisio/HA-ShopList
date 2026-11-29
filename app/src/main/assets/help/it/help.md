# Guida

ShopList mostra una lista della spesa di Home Assistant, oppure una lista offline salvata solo su questo dispositivo. Le modifiche vengono sincronizzate in tempo reale con Home Assistant e con gli altri dispositivi. Senza connessione l’app le conserva e le invia più tardi.

[toc] Indice

## La schermata principale

![Schermata principale](main.webp)

- Inserisci i nuovi articoli nel campo «Nuovo elemento». I suggerimenti vengono dalla cronologia prodotti. Il «?» accanto al campo sceglie il reparto, «+» aggiunge l’articolo.
- Tocca la casella per spuntare un articolo. Tocca il nome per modificarlo, anche il suo reparto.
- Tieni premuto un articolo e trascinalo per ordinare la lista. Gli articoli completati finiscono in basso e si rimuovono con «Elimina completati».

### Cambiare lista

![Menu delle liste](list_menu.webp)

Tocca il nome della lista in alto a sinistra. Vengono proposte tutte le liste di cose da fare di Home Assistant; quella attuale è spuntata.

## Negozi: un ordine per ogni punto vendita

Ogni punto vendita è organizzato in modo diverso. Un negozio memorizza in quale ordine percorri i reparti e quali reparti ci sono.

- Nel negozio la lista segue il tuo percorso, senza andare avanti e indietro.
- I reparti che un negozio non ha (ad es. una gastronomia al discount) si possono nascondere. Non vengono più proposti per i nuovi articoli.
- Esempio: «Supermercato» con il panificio all’ingresso, «Discount» con le bevande per prime, «Mercato» solo con prodotti freschi.

## Collegare liste e negozi

Ogni lista ha il suo negozio. Quale negozio appartiene a quale lista si imposta nella scheda «Liste»; le liste senza negozio usano il primo. Quando cambi lista – nell’app o sull’orologio –, i suoi articoli vengono subito ordinati secondo il suo negozio.

- Esempio: lista «Drogheria» con il negozio «Discount», lista «Mercato» con il negozio «Mercato». Basta toccare la lista e l’ordine è giusto.

## Le impostazioni

Le impostazioni hanno cinque schede. Cambi scheda toccando un’icona o scorrendo di lato. Le modifiche a connessione, visualizzazione della lista e negozi si applicano con «Salva»; gli interruttori agiscono subito. La (i) accanto a molte impostazioni le spiega in dettaglio.

### Connessione

![Scheda Connessione](settings_connection.webp)

- Lista offline: la lista resta solo su questo dispositivo, senza Home Assistant.
- URL di Home Assistant e token di accesso a lungo termine: la connessione al tuo server. Il token si crea in Home Assistant nel tuo profilo, alla voce «Sicurezza».

### Liste

![Scheda Liste](settings_lists.webp)

- Visualizzazione lista: «Semplice» mostra una lista unica, «Per categoria» raggruppa gli articoli per reparto nell’ordine del negozio attivo.
- Le tue liste: tutte le liste di cose da fare di Home Assistant, ognuna con il suo negozio.
- Creare ed eliminare liste richiede il token di un amministratore. Si possono eliminare solo le liste dell’integrazione «Lista di cose da fare locale»; per altre integrazioni Home Assistant rimuoverebbe l’intera integrazione.

### Negozi

![Scheda Negozi](settings_markets.webp)

- Il campo di selezione sceglie quale negozio modificare. La matita lo rinomina, il cestino lo elimina; l’ultimo negozio resta sempre.
- Trascina i reparti dalla maniglia nell’ordine del tuo percorso; l’interruttore nasconde un reparto.

![Aggiungi negozio](market_add.webp)

«+» aggiunge un negozio: nuovo con l’ordine predefinito, oppure come copia di un negozio esistente da adattare soltanto.

### Dati

![Scheda Dati](settings_data.webp)

- Notifiche: l’app reagisce anche in background alle modifiche di Home Assistant.
- Cronologia prodotti: la base dei suggerimenti; qui si può cancellare.
- Backup e ripristino: un file cifrato con connessione, negozi e cronologia prodotti.

## Widget della schermata Home

Quattro widget portano la lista nella schermata Home: tieni premuto sulla schermata Home → Widget → HomeShopList. Tutti mostrano la lista attuale dell’app e se ne può cambiare la dimensione.

- “Lista della spesa”: lista con campo di inserimento, scelta della categoria e cambio lista.
- “Lista”: solo la lista della spesa.
- “Aggiunta rapida”: solo il campo di inserimento con scelta della categoria.
- “Cambio lista”: mostra la lista attuale con il numero di elementi aperti e la cambia.

### Utilizzo

- Un tocco sulla casella spunta un elemento o toglie la spunta. “Elimina completati”, sotto gli elementi completati, li rimuove dopo una conferma.
- Un tocco sul campo di inserimento apre l’inserimento proprio sopra il widget, con suggerimenti dalla cronologia prodotti. Resta aperto, così puoi aggiungere più elementi di seguito.
- Il simbolo accanto al campo sceglie la categoria dei nuovi elementi.
- Un tocco sul nome della lista cambia lista. Il cambio vale per l’app e per tutti i widget.
- La casa e la freccia in alto a destra aprono l’app.
- Un tocco su «Completati» espande gli articoli completati e li comprime di nuovo.
- Imposta colori e opacità di ogni widget quando lo aggiungi, o in seguito dal menu del widget se il tuo launcher lo supporta.
- Finché l’app è in esecuzione, i widget si aggiornano subito. Altrimenti quando li usi e circa ogni 30 minuti.
- Per vedere prima le modifiche, i due widget con la lista hanno l’opzione «Aggiornamento in tempo reale» nelle impostazioni: mentre il telefono è sbloccato, le modifiche appaiono in pochi secondi. Se è disattivata, il pulsante di aggiornamento in alto ricarica la lista.

## Offline

- Senza connessione puoi continuare a spuntare e aggiungere articoli. Le modifiche restano assegnate alla loro lista e vengono inviate appena la connessione torna.

## L’orologio (Wear OS)

![Orologio](wear.webp)

- L’orologio riprende automaticamente dal telefono connessione, liste e negozi.
- In alto a sinistra cambi lista; il telefono la cambia insieme. Al centro vedi il numero di articoli ancora da prendere; «+» aggiunge un articolo.
- Tocca un articolo per spuntarlo. «Elimina completati» in fondo alla lista rimuove gli articoli spuntati. Gli articoli completati sono compressi. Tocca «Completati» per mostrarli.
- Senza connessione l’orologio continua con l’ultima lista caricata; il cerchio intorno al numero diventa arancione. Le modifiche vengono inviate appena la connessione torna.
- Il riquadro mostra il numero di articoli ancora da prendere della lista attuale.

### Aggiungere articoli

- «+» apre l’inserimento di testo dell’orologio – tastiera o voce, a seconda dell’orologio – con i tuoi prodotti più usati come suggerimenti.
- I prodotti già noti ricevono automaticamente la loro categoria.
- Per i prodotti nuovi scegli la categoria tramite la sua icona. Vengono proposte le categorie attive nel negozio della lista attuale, nel suo ordine. ✕ aggiunge l’articolo senza categoria, «Indietro» annulla.
