# Testlijst op de Thor

Vink af na elke release. Zet bij een mislukking: versie, wat je deed, wat er gebeurde, en deel via
Instellingen > About > "Share app log" of Diagnostics > "Send bug report".

## Tweede scherm
- [ ] Dimmen na de ingestelde tijd; aanraking haalt de helderheid terug (ook na de klok)
- [ ] Grote klok tijdens dimmen, batterij-indicator zichtbaar
- [ ] Couch-modus en up-next aftelling
- [ ] Preset volgt het netwerk (wifi/mobiel) als de optie aan staat
- [ ] Lay-outprofielen opslaan en wisselen
- [ ] Schermen verwisselen: terugval na 10 s als je niet bevestigt

## Afspelen
- [ ] Start YouTube-video binnen redelijke tijd (noteer seconden)
- [ ] Stats-overlay (rechter stick): kwaliteit, buffer, laagste buffer, gedropte frames
- [ ] Hapering langer dan 10 s: logbestand wordt bewaard in Download/
- [ ] Audio-only: hoofdscherm zwart, tik om te kijken

## Updates en installatie
- [ ] Updatescherm: download met voortgang, installatie via systeeminstaller
- [ ] Rechten voor "apps installeren" worden gevraagd

## Bibliotheek
- [ ] Download, auto-download en venster voor uren
- [ ] Diagnostics: grootste downloads en opruimvoorstel (30 dagen)
- [ ] Back-up naar tekst en QR, terugzetten
- [ ] Widget toont laatste video; knoppen Play / pause en Next werken tijdens afspelen
- [ ] Diagnostics: "Source problems" verschijnt na een bronfout
- [ ] Lay-outprofiel wisselt mee met wifi/mobiel

## Nieuw in 0.27.0
- [ ] Tweede scherm > Controls: slaaptimer Off/15/30/60 werkt; het label op het hoofdscherm volgt
- [ ] Tijdens een timer verschijnt "+15"; bij "End of video" staat er geen "+15"

## Nieuw in 0.26.0
- [ ] Video op 1,5× zetten, app herstarten, dezelfde video opnieuw openen: hij start op 1,5×
- [ ] Een andere video van hetzelfde kanaal start op de kanaalsnelheid (of 1× als die niet is gezet)
- [ ] Bij dezelfde video 1× kiezen en opnieuw openen: hij start op 1×
- [ ] Instellingen > Controller: "Previous chapter"/"Next chapter" aan een knop binden; op een video
      met hoofdstukken springt die knop, op een video zonder doet hij niets
- [ ] Tweede scherm > Queue > "Save as playlist": er komt een afspeellijst met de wachtrij

## Nieuw in 0.25.0
- [ ] Instellingen > Backup & restore > "Export queue": deelbaar tekstbestand; "Import queue" voegt de
      video's achteraan toe (ook na een herinstallatie)
- [ ] Diagnostics > "Downloads in progress": status en reden zichtbaar; "Retry now" start meteen
- [ ] Een download laten mislukken en daarna via Diagnostics met "Retry now" opnieuw starten

## Nieuw in 0.24.0
- [ ] Video met hoofdstukken: L1/R1 springt naar het vorige/volgende hoofdstuk; zonder hoofdstukken
      schuift het nog steeds 10 s (Instellingen > Controller > "Chapter skip on shoulders" uit = altijd 10 s)
- [ ] Terug aan het begin van een hoofdstuk gaat naar het vorige; later in het hoofdstuk herstart het
- [ ] Tweede scherm > Queue: "Shuffle upcoming" en "Clear queue" (met bevestiging); de spelende video blijft
- [ ] Instellingen > Backup & restore > "Export watch history (CSV)": deelbaar bestand, opent in een spreadsheet
- [ ] Download laten mislukken (vliegtuigmodus aan/uit): na ±1 minuut probeert hij het zelf opnieuw,
      daarna 5, 15, 60 min; herstart van de app reset de teller niet

## Nieuw in 0.23.0
- [ ] Zet een paar video's in de wachtrij, sluit de app helemaal af en open hem opnieuw: de wachtrij staat er nog, er start niets vanzelf
- [ ] Opties > Queue > "Shuffle upcoming": de volgorde na de huidige video verandert, de huidige video blijft spelen
- [ ] Opties > Queue > "Save as playlist": er komt een afspeellijst "Queue <datum tijd>" in de bibliotheek met alle video's
- [ ] Slaaptimer 15 min aanzetten, daarna "+15 min": het label wordt ongeveer 30 min; bij "End of video" staat de knop er niet

## Nieuw in 0.21.0
- [ ] "Play next" in het optiesheet: de video staat daarna direct na de huidige in de wachtrij (ook op het tweede scherm)
- [ ] Slaaptimer: de laatste 20 seconden faden, daarna pauze; de timer annuleren herstelt het volume meteen

## Nieuw in 0.20.0
- [ ] Afspeellijst "Keep offline" downloadt alle video's; "Remove offline copy" haalt ze weg
- [ ] Na een dag staat er een bestand in Android/data/<app>/files/backups
- [ ] "Search everything" vindt iets uit geschiedenis, downloads, ondertitels en bladwijzers; tik speelt af
- [ ] Na een plugin-update toont Diagnostics "Back to v…" en werkt de bron daarna nog
- [ ] Op mobiele data start de video iets later maar hapert minder

- [ ] Zoekpagina op het tweede scherm: toetsenbord verschijnt, resultaat speelt op het hoofdscherm

## Leesbaarheid (beide schermen)
- [ ] Tekstgrootte op de grootste stand: geen afgekapte knoppen in Instellingen en op het tweede scherm
- [ ] Knoppen op het tweede scherm zijn met de duim te raken (couch-modus aan en uit)
- [ ] Gedimde klok is leesbaar op armlengte
