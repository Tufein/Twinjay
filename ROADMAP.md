# TwinJay roadmap, ronde 11

Opgesteld op 2026-12-10, na release 0.27.0-thor.1. De vorige roadmap (ronde 10) is deels gebouwd;
wat nog openstond staat hieronder opnieuw. Dit is een voorstel, geen belofte.
Formaat: S = enkele uren, M = een dag, L = meerdere dagen. Alles is alleen door CI getest, niet op de Thor.

## Gebouwd in 0.27.0

| # | Item | Wat het doet |
|---|------|--------------|
| — | Slaaptimer op het tweede scherm | Controls-tab: Off / 15 / 30 / 60 min en "+15" zonder naar het hoofdscherm te gaan. |

## Gebouwd in 0.26.0

| # | Item | Wat het doet |
|---|------|--------------|
| 15 | Snelheid per video onthouden | Een snelheid die je bij een video kiest blijft bij die video; andere video's houden de kanaalsnelheid. 1× wist de uitzondering. |

## Gebouwd in 0.25.0

| # | Item | Wat het doet |
|---|------|--------------|
| 14 | Wachtrij importeren/exporteren | Instellingen > Backup & restore: de wachtrij als tekstbestand delen en op een ander toestel weer toevoegen. |
| — | Wachtrij zichtbaar in Diagnostics | "Downloads in progress" toont wachtende en mislukte downloads, de reden en de volgende poging; "Retry now" zet de wachttijd terug. |

## Gebouwd in 0.24.0

| # | Item | Wat het doet |
|---|------|--------------|
| 9 | Hoofdstuk vooruit/terug op de schouderknoppen | L1/R1 springen naar het vorige/volgende hoofdstuk als de video hoofdstukken heeft; anders de ingestelde stap. Uit te zetten in Instellingen > Controller. |
| 10 | Wachtrij op het tweede scherm: husselen en wissen | Queue-tab heeft "Shuffle upcoming" en "Clear queue"; de spelende video blijft staan. |
| 12 | Kijkgeschiedenis exporteren (CSV) | Instellingen > Backup & restore > "Export watch history (CSV)". |
| 7 | Downloads opnieuw proberen met toenemende wachttijd | 1, 5, 15, 60, 180, 360 minuten; de teller overleeft een herstart en een WorkManager-taak wekt de wachtrij. |

## Nog open uit de vorige roadmaps

| # | Item | Status |
|---|------|--------|
| 4 | YouTube sneller starten | Wacht op een afspeellog van de Thor (Diagnostics > Share playback log). Zonder log is gokken. |
| 5 | Oude releases opruimen | Wacht op akkoord van Stefan, want verwijderen kan niet terug. De workflow `cleanup-releases.yml` staat klaar. |
| 6 | Testrondje op het toestel | `docs/validation/thor-device-checklist.md` bevat nu ook 0.25.0. Alles sinds 0.9.0 is ongetest op de Thor. |

## Voorstel voor volgende rondes

| # | Item | Waarom | Omvang |
|---|------|--------|--------|
| 11 | Kleur van het tweede scherm uit de thumbnail | Retro-arcade gevoel; raakt de Compose-thema's, dus eerst op het toestel proberen. | M |
| 13 | Echte volume-normalisatie met loudness-data | Nu een schatting; echte data bestaat alleen als de bron het levert. | L |

## Volgorde

1. Eerst het testrondje (6) en het afspeellog voor punt 4; dat bepaalt wat echt stuk is.
2. 11 en 13 pas na het testrondje.

## Open vragen voor Stefan

- Mag het opruimen van oude releases (punt 5) nu door?
- Welke van de nieuwe functies gebruik je echt? Wat ongebruikt blijft kan weg.
