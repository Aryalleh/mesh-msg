// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
#include "board.h"

#include <Arduino.h>
#include <FS.h>
#include <LittleFS.h>

#include <vector>
#include <esp_heap_caps.h>
#include <esp_random.h>
#include <esp_system.h>
#include <mbedtls/platform.h>


namespace board {

namespace {

void deselect(int pin) {
  pinMode(pin, OUTPUT);
  digitalWrite(pin, HIGH);
}

void hold_low(int pin) {
  pinMode(pin, OUTPUT);
  digitalWrite(pin, LOW);
}

}  // namespace

uint64_t now_ms() {
  static uint32_t last = 0;
  static uint64_t high = 0;
  uint32_t m = millis();
  if (m < last) high += uint64_t(1) << 32;
  last = m;
  return high | m;
}

uint32_t random32() { return esp_random(); }

namespace {

constexpr size_t kTlsSmall = 256;  // below this, internal RAM first (many tiny blocks)

void* tls_calloc(size_t n, size_t size) {
  if (size && n > SIZE_MAX / size) return nullptr;
  size_t bytes = n * size;
  const uint32_t ext = MALLOC_CAP_SPIRAM | MALLOC_CAP_8BIT, in = MALLOC_CAP_INTERNAL | MALLOC_CAP_8BIT;
  void* p = heap_caps_calloc(n, size, bytes < kTlsSmall ? in : ext);
  return p ? p : heap_caps_calloc(n, size, bytes < kTlsSmall ? ext : in);
}

void tls_free(void* p) { heap_caps_free(p); }

}  // namespace

void tls_memory_in_psram() {
  if (heap_caps_get_total_size(MALLOC_CAP_SPIRAM) > 0) mbedtls_platform_set_calloc_free(tls_calloc, tls_free);
}

void random_bytes(uint8_t* out, size_t n) {
  while (n > 0) {
    uint32_t r = random32();
    size_t k = n < 4 ? n : 4;
    memcpy(out, &r, k);
    out += k;
    n -= k;
  }
}

void init() {
#ifdef RADIO_POWER_PIN
  pinMode(RADIO_POWER_PIN, OUTPUT);
  digitalWrite(RADIO_POWER_PIN, HIGH);
  delay(10);
#endif
  // Chip selects on the display bus (LCD, touch, SD card) idle high.
#ifdef LCD_CS
  deselect(LCD_CS);
#endif
#ifdef TOUCH_CS
  deselect(TOUCH_CS);
#endif
#ifdef SD_CS
  deselect(SD_CS);
#endif
  // Strapping pins 46 (backlight) and 45 (I2S DOUT) stay low: off, no pop.
#ifdef LCD_BL
  hold_low(LCD_BL);
#endif
#ifdef I2S_DOUT
  hold_low(I2S_DOUT);
#endif
#ifdef VIBRA_PIN
  hold_low(VIBRA_PIN);
#endif
#ifdef KB_INT
  pinMode(KB_INT, INPUT_PULLUP);  // keyboard module, open drain
#endif
#ifdef SETUP_SWITCH_PIN
  pinMode(SETUP_SWITCH_PIN, INPUT_PULLUP);  // switch to GND
#endif
}

void led(bool on) {
#ifdef LED_PIN
  digitalWrite(LED_PIN, on ? HIGH : LOW);
#else
  (void)on;  // the handheld has no LED: activity shows on the screen
#endif
}

bool setup_switch_on() {
#ifdef SETUP_SWITCH_PIN
  return digitalRead(SETUP_SWITCH_PIN) == LOW;
#else
  return false;
#endif
}

uint16_t battery_mv() {
#ifdef BATTERY_ADC_PIN
  uint32_t mv = analogReadMilliVolts(BATTERY_ADC_PIN);
  return uint16_t(mv * BATTERY_MULT_X100 / 100);
#else
  return 0;
#endif
}

void reboot() {
  delay(50);
  ESP.restart();
  for (;;) {
  }
}

// ---- storage ----

bool storage_begin() { return LittleFS.begin(true); }

size_t storage_read(const char* path, void* buf, size_t cap) {
  File f = LittleFS.open(path, "r");
  if (!f) return 0;
  size_t n = f.read(static_cast<uint8_t*>(buf), cap);
  f.close();
  return n;
}

bool storage_write(const char* path, const void* buf, size_t n) {
  File f = LittleFS.open(path, "w");
  if (!f) return false;
  bool ok = f.write(static_cast<const uint8_t*>(buf), n) == n;
  f.close();
  return ok;
}

bool storage_remove(const char* path) { return LittleFS.remove(path); }

namespace {
// The entries of a directory (full paths), read before anything is removed.
std::vector<String> list_dir(const String& path) {
  std::vector<String> out;
  File d = LittleFS.open(path);
  if (!d || !d.isDirectory()) return out;
  for (String c = d.getNextFileName(); c.length(); c = d.getNextFileName()) out.push_back(c);
  d.close();
  return out;
}

// Removes path (a file, or a directory with everything in it).
bool remove_tree(const String& path) {
  File f = LittleFS.open(path);
  if (!f) return false;
  const bool dir = f.isDirectory();
  f.close();
  if (!dir) return LittleFS.remove(path);
  bool ok = true;
  for (const String& c : list_dir(path)) ok &= remove_tree(c);
  return LittleFS.rmdir(path) && ok;
}
}  // namespace

bool storage_format() {
  // Everything but the browser client (/web): it comes only with the flasher's
  // "Install everything", and the board's web page needs it (404 without).
  if (!LittleFS.exists("/web")) return LittleFS.format();
  bool ok = true;
  for (const String& c : list_dir("/"))
    if (c != "/web") ok &= remove_tree(c);
  return ok;
}

bool storage_has(const char* path) { return LittleFS.exists(path); }

}  // namespace board
