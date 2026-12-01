// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
// Wi-Fi side of the board (docs/board.md §2, §5):
//
//   setup switch ON, no Wi-Fi saved yet, or a host sent HOTSPOT 1
//                    → hotspot "Mava-XXXX" (WPA2, device password) with a
//                      captive portal: the setup panel opens by itself on the
//                      phone or laptop that joins. Station mode is off.
//   otherwise        → hotspot off; the board joins the saved Wi-Fi and the
//                      relay worker runs the gateway session with the relay:
//                      uploads what the relay does not have (with the relay's
//                      proof of work), long-polls /v1/gateway for receipts and
//                      for the identities announced near the board, and hands
//                      those packets to the node (LoRa + USB + BLE).
//
// The switch is read live: flipping it changes mode without a reboot.
#pragma once

#include <cstddef>
#include <cstdint>

#include <string>

#include "node.h"

namespace net {

constexpr uint32_t kSettingsMagic = 0x4d564e31;  // "MVN1"
constexpr const char* kDefaultPassword = "12345678";  // WPA2 needs 8 or more

struct Settings {
  uint32_t magic = kSettingsMagic;
  char wifi_ssid[33] = {};
  char wifi_pass[65] = {};
  char relay_url[96] = "https://eu-1.mfadem.ir";
  // Device password: hotspot (WPA2) and setup panel. kDefaultPassword until
  // changed in the panel; printed on the USB log.
  char password[17] = {};
  uint32_t ble_passkey = 0;  // 6 digits, BLE pairing
  // Meshtastic channel (meshtastic::Channel): name + PSK (1 byte = short index).
  char channel[12] = "LongFast";
  uint8_t psk[32] = {1};
  uint8_t psk_len = 1;
  uint8_t relay_on = 1;  // run the gateway session when Wi-Fi is up
  uint8_t carrier = 0;   // also carry undelivered traffic for the relay's region
  uint8_t pad = 0;
  uint16_t quota_kb_h = 512;  // carrier budget
};

// What the main loop provides to the panel.
struct Hooks {
  // A new Meshtastic channel was saved (called with the node lock held).
  void (*channel_changed)(const Settings& s) = nullptr;
};

bool load(Settings& s);
bool save(const Settings& s);
// First boot: device password and BLE passkey.
void init_secrets(Settings& s);

// node_lock: a FreeRTOS mutex; the main loop holds it while it runs the
// node, the relay worker takes it for each node call.
bool begin(Settings& s, mesh::node::Node& node, void* node_lock, const Hooks& hooks);
// Hamyar presence report (presence_node): POST body to url with x-node / x-node-sig. HTTP status, < 0 on errors.
// Blocking: call from a worker task, Wi-Fi up.
int post_presence(const char* url, uint32_t node_id, const char* sig, const char* body, size_t n);
// Switch, hotspot, portal and web panel. Main loop, node lock held.
void loop(mesh::route::Millis now);

// The handheld's messenger as one account shared with the browser app
// (docs/web-access.md): the iPhone shows the board's own chats and sends as
// the board, after logging in with the device password. JSON in and out.
struct Account {
  virtual ~Account() = default;
  virtual std::string me() = 0;                              // {"name","link","hash"}
  virtual std::string chats() = 0;                           // [{"hash","name","saved","last"}]
  virtual std::string messages(const std::string& hash) = 0;  // [{"mine","text","time","status"}]
  virtual bool send(const std::string& hash, const std::string& text) = 0;
  virtual std::string add(const std::string& link, const std::string& name) = 0;  // {"hash","name"} or ""
  virtual bool set_name(const std::string& name) = 0;
  virtual uint32_t revision() = 0;
};
void set_account(Account* a);

// From a trusted host (USB, BLE: SET_WIFI / HOTSPOT); host::kAck* status.
// Main loop, node lock held.
uint8_t set_wifi(const mesh::host::WifiConfig& w);
uint8_t hotspot(bool on);
const char* ap_name();  // "Mava-XXXX"

enum class Mode : uint8_t { Off, Setup, Station };
Mode mode();
bool wifi_up();
const char* relay_state();  // short text for logs and the panel
// Packets sent up to the relay and taken from it since boot.
uint32_t relay_up();
uint32_t relay_in();
// The relay host in use (name or IP address; "" = none yet): calls ask its
// STUN reflectors (UDP 3478 / 3479) for the board's public address. Any task.
std::string relay_host();
// The address a browser on the same network opens ("" = no network).
const char* web_url();

}  // namespace net
