// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]

package daemon

import (
	"path/filepath"
	"testing"
)

func TestDefaultConfigParses(t *testing.T) {
	dir := t.TempDir()
	cfg, err := LoadConfig(filepath.Join(dir, "meshd.toml"), dir)
	if err != nil {
		t.Fatal(err)
	}
	if cfg.LoRa.Enabled || cfg.LoRa.Port != "/dev/ttyACM0" || !cfg.LAN.Enabled || cfg.UI != "127.0.0.1:7878" {
		t.Fatalf("%+v", cfg)
	}
	if !cfg.Gateway.Enabled || cfg.Gateway.Mode != "targeted" {
		t.Fatalf("gateway should be on (targeted) by default: %+v", cfg.Gateway)
	}
	if len(cfg.Relays) != 1 || cfg.Relays[0].Name != "eu-1" || cfg.Relays[0].URL != "https://eu-1.mfadem.ir" || cfg.Relays[0].Via != "direct" {
		t.Fatalf("default relay: %+v", cfg.Relays)
	}
}
