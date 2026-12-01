<p align="center"><img src="assets/logo.png" alt="Mava logo" width="160"></p>

# Mava (mesh-msg)

English | [فارسی](README.fa.md)

An off-grid, censorship-resistant messenger built as a **mesh of meshes**.

Messages travel over whatever path exists:

| Tier | Transport | Range | Payload |
|---|---|---|---|
| 0 — Local | BLE, Wi-Fi Direct, Wi-Fi Aware (phone ↔ phone) | 10–100 m per hop | Text + small media |
| 1 — LoRa | LoRa nodes **broadcast**: gateway nodes take packets from a relay and broadcast them to every node in range — offline users, or other relays with no connection to the origin | 2–15 km per hop | Text only (~200 B packets) |
| 2a — Regional | Phones/PCs on a country's domestic network → in-region relay | One country, even during an international blackout | Anything |
| 2b — Global | Federated relays (EU, US, Asia, AU); regions joined by volunteer **bridges** (VPN, Starlink, unfiltered SIM) | Global | Anything |

Chats are one-to-one, **private groups** (a member list: each message goes to every member separately, with ✓✓ per member), **regional public chats**
(one per city or country name, e.g. `#tehran`) and one **global public chat** (`#global`).
All of them travel over every tier above (the global chat skips LoRa to save airtime).

Any phone or PC that can reach a relay can register as a **gateway** ("I'm online — send me
traffic for the mesh around me"). Clients: Android, and desktop (Linux first, then Windows
and macOS).

The relay list updates itself: apps ship the official list ([network/relays.json](network/relays.json),
starting with the original relay eu-1), refresh it, learn relays from other relays, and pass the
relay they use to nearby phones, PCs and LoRa nodes, so a new relay spreads through the mesh even
where the old one is blocked. Each relay is checked before use. The list is kept on the device, so
apps start with it at once and still have it in a blackout, and the signed official list is handed
from phone to phone over Bluetooth and LAN to devices that can't reach GitHub.

```
   City A                          ~10 km                         City B
 ┌──────────────────┐                                    ┌──────────────────┐
 │ 📱──BLE──📱──📱   │      LoRa backbone (rooftops)      │   📱──📱──BLE──📱 │
 │      📱──BLE──📡──┼────────────────────────────────────┼──📡──BLE──📱      │
 │  (has VPN) 📱     │                                    │     📱 (online)   │
 └───────┼──────────┘                                    └───────┼──────────┘
         └──────────── Internet relay servers (Tier 2) ──────────┘
```

## Core principles

- **Delay-tolerant / store-and-forward** — nodes hold encrypted messages until a better route appears.
- **Identity = public key** — no phone numbers, no accounts.
- **End-to-end encryption above every transport** — relays, LoRa nodes and servers carry only ciphertext. No custom crypto.
- **Transport-agnostic routing** — each tier is just an interface; pick the cheapest one that works.
- **Survives server loss** — Tier 2 is optional; Tiers 0 and 1 work without any internet.
- **Photos, voice and video messages, files** — sent apart from messages so chats never lag: phone to phone over Bluetooth/Wi-Fi/direct internet links (both online). Files marked *important* also go through a relay and reach someone who is offline, a few per day per user. Never over LoRa.

## Threat model highlights

Designed with internet shutdowns (e.g. Iran) in mind: radio direction-finding, device seizure,
blocked servers, no app-store access. See [docs/threat-model.md](docs/threat-model.md).

## Design docs

- [Architecture](docs/architecture.md) — tiers, components, message path
- [Protocol](docs/protocol.md) — identity, packet format, encryption, routing
- [Core](docs/core.md) — shared Go core (protocol, crypto, router)
- [Server](docs/server.md) — regional & global relays, gateways, bridges
- [Desktop](docs/desktop.md) — `meshd` client / gateway / bridge (Linux first)
- [Android](docs/android.md) — app, phone-to-phone mesh
- [Firmware](docs/firmware.md) — LoRa node hardware framework
- [Threat model](docs/threat-model.md)
- [Decisions](docs/decisions.md) · [Roadmap](docs/roadmap.md)

## Blueprint

[![Mava blueprint](docs/images/mava-blueprint.png)](docs/images/mava-blueprint.pdf)

The whole project on one poster (PNG 7200×4800, vector PDF): `python3 hardware/blueprint/blueprint.py`.

## Status

M0–M3 implemented: Go core, simulator, relay and Linux desktop (`meshd` + `mesh`),
with language-neutral test vectors. M4 (LoRa firmware): the whole node
(protocol, router, MAC, store, host link) is board-independent and host-tested against the same
vectors (`make -C firmware test`); `scripts/e2e-lora.sh` sends a text PC → node → repeater →
node → PC with real firmware nodes on a simulated radio; the firmware for the Mava custom
board (ESP32-S3 + SX1262: USB, BLE and Wi-Fi relay at once, LoRa on the Meshtastic backbone,
setup hotspot behind a physical switch — [docs/board.md](docs/board.md)) builds but is not yet
verified on hardware. M5 (Android): the core is bound with gomobile
(`mobile/`), and `android/` has the app — Compose UI in Persian and English, BLE mesh
transport, USB LoRa link, foreground service — built and tested on the JVM, not yet on phones.
See [roadmap](docs/roadmap.md).

## Layout

```
docs/        design docs
spec/        protocol test vectors
core/        shared Go core: protocol, crypto, router, store, relay client
server/      relay server (Go)
desktop/     meshd daemon + CLI + web UI (Go; Linux first)
android/     Android app (Kotlin + Go core via gomobile)
firmware/    LoRa node firmware (C++ / PlatformIO)
sim/         network simulator (Go, uses core/)
```

## License

This project is **source-available**, not open source.

Licensed under the [PolyForm Noncommercial License 1.0.0](./LICENSE).

### You may
- Read, study, and modify the code
- Use it for personal projects, learning, and hobby use
- Use it for non-commercial research and education

### You may NOT (without a commercial license)
- Use it in or for a business, company, startup, or any for-profit activity
- Use it in a product or service that is sold, subscribed to, or monetized
- Use it internally at a company, even if you don't sell it
- Offer it as a hosted service (SaaS) or resell/redistribute it commercially

This applies to companies, organizations, contractors, and universities
when the use is commercial or part of a paid or sponsored commercial project.

### Commercial licensing
Need to use this commercially? Contact me for a commercial license via my
GitHub profile: https://github.com/Aryalleh

Unlicensed commercial use is a copyright violation, and I reserve the right
to enforce my rights.

Copyright (c) 2026 Aryalleh. All rights reserved except as granted above.
