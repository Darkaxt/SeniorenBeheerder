# Bugregister Beheerder

| ID | Prioriteit | Bevinding | Status |
| --- | --- | --- | --- |
| ADM-01 | P0 | Geëxporteerde interne broadcast en ontbrekende afzendercontrole op antwoorden. | Interne receiver en package-scoped broadcast, beschermde Android SMS-ontvanger, volledige nummervergelijking. Cryptografische authenticatie open. |
| ADM-02 | P0 | Commando-, PIN-, nummer- en locatiewaarden kwamen in debuglogs. | Verwijderd uit de Beheerder-sms-paden. Toets systeem- en providerlogs op fysieke toestellen. |
| ADM-03 | P0 | Historische workflow kan een APK met debugcertificaat als gewone release publiceren. | Nieuwe branchworkflow bouwt testartifacts met leesrechten. Productiecertificaat en goedgekeurde vrijgavestroom open. |
| ADM-04 | P0 | v0 heeft geen geauthenticeerde pairing, rechten, intrekking, replaycontrole of versleuteling. | Gezamenlijk v1-ontwerp en migratie open. |
| ADM-05 | P1 | Schakelaars gebruikten ON/OFF waar historische Launcher AAN/UIT verwachtte. | Beheerder zendt AAN/UIT. Vier broncombinaties gecontroleerd. |
| ADM-06 | P1 | Statusantwoord bevatte een volumelabel en impliciet stil-icoon. Historische parser verwachtte andere velden. | Parser en gedeelde fixtures bijgewerkt. |
| ADM-07 | P1 | Inkomende sms-delen werden onafhankelijk verwerkt. Lange uitgaande sms en Android 23–30 hadden geen passende fallback. | Multipart en API-fallback toegevoegd. Provider- en multi-SIM-tests open. |
| ADM-08 | P1 | Beheerder gaat soms uit van een geslaagde opdracht na lokale verzending. Geen duurzame correlatie of antwoordopvang zonder UI. | Afleverbevestiging, wachttijd, verzoekcorrelatie en achtergrondherstel open. |
| ADM-09 | P1 | Voorraad en medicijnnaam met spaties, timeoutlabels en agenda-/wekkerlijst delen ongelijke aannames. | In canoniek contract en toestelmatrix opnemen. |
| ADM-10 | P1 | Brede historische rechten, back-up van ingesteld nummer en onbevestigde privacyclaims. | Beheervoorkeur uitgesloten van cloud- en toesteloverdracht. UI vraagt alleen sms-rechten. De privacytekst beschrijft sms en kaarttegels. Overige manifestrechten bij fysieke toestellen toetsen. |
| ADM-11 | P2 | Releasebeschrijving claimt 35+ volledig werkende commando's en README noemt 1.1. | 32 unieke UI-commandonamen, buildversie 1.0. In README gecorrigeerd. |
| ADM-12 | P2 | De kaart op het dashboard tekende OpenStreetMap-tegels met "403 Access blocked" in plaats van de straat waar zij is. | Opgelost. De tegelbron MAPNIK van osmdroid heeft de vlag voor een genormaliseerde user agent: bij elk tegelverzoek stuurt osmdroid dan niet de ingestelde naam maar "<application id>/<versiecode>" (com.example.seniorenbeheerder.debug/1), en die blokkeert OSM. Gevonden met de downloaderlogs van osmdroid en de bytecode van TileDownloader. De kaart gebruikt nu een eigen bron OSM_TILES (zelfde server en limieten, zonder die vlag, eigen cachenaam zodat geblokkeerde tegels niet terugkomen). Op de emulator gecontroleerd: echte straten. |
