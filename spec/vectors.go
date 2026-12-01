// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]

// Package spec generates the language-neutral test vectors in
// spec/test-vectors/vectors.json. Every implementation of the outer protocol
// (Go core, C++ firmware) must reproduce them exactly.
//
//	go run ./spec/cmd/genvectors > spec/test-vectors/vectors.json
package spec

import (
	"bytes"
	"encoding/hex"
	"time"

	"github.com/Aryalleh/mesh-msg/core/announce"
	"github.com/Aryalleh/mesh-msg/core/e2e"
	"github.com/Aryalleh/mesh-msg/core/hostlink"
	"github.com/Aryalleh/mesh-msg/core/identity"
	"github.com/Aryalleh/mesh-msg/core/packet"
	"github.com/Aryalleh/mesh-msg/core/textenc"
)

// Vectors is the JSON document.
type Vectors struct {
	Version   int              `json:"version"`
	Constants map[string]int   `json:"constants"`
	Headers   []HeaderVector   `json:"headers"`
	IncHop    []IncHopVector   `json:"inc_hop"`
	Fragments []FragmentVector `json:"fragments"`
	Frames    []FrameVector    `json:"frames"`
	Identity  []IdentityVector `json:"identities"`
	Announces []SignedVector   `json:"announces"`
	Receipts  []SignedVector   `json:"receipts"`
	Text      []TextVector     `json:"text"`
	E2E       []E2EVector      `json:"e2e"`
	HostLink  HostLinkVectors  `json:"hostlink"`
}

// HostLinkVectors cover the node ↔ phone/PC byte stream (core/hostlink).
type HostLinkVectors struct {
	Frames  []HostFrameVector `json:"frames"`
	Configs []ConfigVector    `json:"configs"`
	Status  StatusVector      `json:"status"`
	Presets []hostlink.Preset `json:"presets"`
	Regions []hostlink.Region `json:"regions"`
}

type HostFrameVector struct {
	Kind    byte   `json:"kind"`
	Payload string `json:"payload"`
	Encoded string `json:"encoded"` // including the trailing 0x00
}

type ConfigVector struct {
	Role        byte   `json:"role"`
	Region      byte   `json:"region"`
	Preset      byte   `json:"preset"`
	FreqHz      uint32 `json:"freq_hz"`
	TxDBm       int8   `json:"tx_dbm"`
	Name        string `json:"name"`
	AnnounceMin uint16 `json:"announce_min"`
	TLV         string `json:"tlv"`
}

type StatusVector struct {
	Status  hostlink.Status `json:"status"`
	Encoded string          `json:"encoded"`
}

type HeaderVector struct {
	Name      string `json:"name"`
	Type      uint8  `json:"type"`
	Ctx       uint8  `json:"ctx"`
	HopCount  uint8  `json:"hop_count"`
	MaxHops   uint8  `json:"max_hops"`
	ID        string `json:"id"`
	Dest      string `json:"dest"`
	FragIndex uint8  `json:"frag_index"`
	FragCount uint8  `json:"frag_count"`
	Body      string `json:"body"`
	Encoded   string `json:"encoded"`
}

type IncHopVector struct {
	In  string `json:"in"`
	Out string `json:"out"` // "" = must be dropped (hop limit)
}

type FragmentVector struct {
	BodyLen   int      `json:"body_len"`
	MaxSize   int      `json:"max_size"`
	Fragments []string `json:"fragments"` // encoded
}

// FrameVector: LoRa link frame = sender short id || packet.
type FrameVector struct {
	SenderID uint8  `json:"sender_id"`
	Packet   string `json:"packet"`
	Frame    string `json:"frame"`
}

type IdentityVector struct {
	Seed     string `json:"seed"`
	X25519   string `json:"x25519_pub"`
	Ed25519  string `json:"ed25519_pub"`
	DestHash string `json:"dest_hash"`
	URI      string `json:"uri"`
}

type SignedVector struct {
	Seed    string `json:"seed"`
	Packet  string `json:"packet"`
	Valid   bool   `json:"valid"`
	Comment string `json:"comment"`
	Acked   string `json:"acked,omitempty"`
}

// E2EVector is a DATA body sealed by core/e2e with a fixed ephemeral key
// (Noise K: known contact, X: first contact). The recipient must open it to
// the same inner payload; a sealer with the same ephemeral must produce it.
type E2EVector struct {
	Pattern       string `json:"pattern"` // "K" or "X"
	SenderSeed    string `json:"sender_seed"`
	RecipientSeed string `json:"recipient_seed"`
	Ephemeral     string `json:"ephemeral"` // X25519 private key of e
	PacketID      string `json:"packet_id"`
	ContentType   uint8  `json:"content_type"`
	Time          uint32 `json:"time"`
	Content       string `json:"content"`
	Body          string `json:"body"`
}

type TextVector struct {
	Text        string `json:"text"`
	ContentType uint8  `json:"content_type"`
	Encoded     string `json:"encoded"`
}

func h(b []byte) string { return hex.EncodeToString(b) }

func seed(n byte) []byte {
	s := make([]byte, 64)
	for i := range s {
		s[i] = n + byte(i)
	}
	return s
}

// Generate builds the vectors deterministically.
func Generate() Vectors {
	v := Vectors{Version: 1, Constants: map[string]int{
		"version": packet.Version, "header_size": packet.HeaderSize,
		"lora_radio_max": packet.LoRaRadioMax, "lora_link_header": packet.LoRaLinkHeader,
		"lora_mtu": packet.LoRaMTU, "max_fragments": packet.MaxFragments,
		"frag_body_size": packet.FragBodySize, "default_max_hops": packet.DefaultMaxHops,
	}}

	id := packet.ID{0x01, 0x23, 0x45, 0x67, 0x89, 0xab, 0xcd, 0xef}
	dest := packet.Hash{0xde, 0xad, 0xbe, 0xef, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12}
	headers := []struct {
		name string
		p    packet.Packet
	}{
		{"data", packet.Packet{Type: packet.TypeData, MaxHops: 8, ID: id, Dest: dest, Body: []byte("hello")}},
		{"data-priority-nolora-hop3", packet.Packet{Type: packet.TypeData, Ctx: packet.CtxPriority | packet.CtxNoLoRa, HopCount: 3, MaxHops: 15, ID: id, Dest: dest, Body: []byte{0}}},
		{"receipt-empty-body", packet.Packet{Type: packet.TypeReceipt, MaxHops: 8, ID: id, Dest: dest}},
		{"announce", packet.Packet{Type: packet.TypeAnnounce, MaxHops: 4, ID: id, Dest: dest, Body: []byte{1, 2, 3}}},
		{"fragment-2-of-3", packet.Packet{Type: packet.TypeData, Ctx: packet.CtxFragmented, MaxHops: 8, ID: id, Dest: dest, FragIndex: 1, FragCount: 3, Body: []byte("frag")}},
		{"fragment-15-of-16", packet.Packet{Type: packet.TypeData, Ctx: packet.CtxFragmented, MaxHops: 8, ID: id, Dest: dest, FragIndex: 15, FragCount: 16, Body: []byte{0xff}}},
	}
	for _, c := range headers {
		p := c.p
		v.Headers = append(v.Headers, HeaderVector{
			Name: c.name, Type: uint8(p.Type), Ctx: p.Ctx, HopCount: p.HopCount, MaxHops: p.MaxHops,
			ID: h(p.ID[:]), Dest: h(p.Dest[:]), FragIndex: p.FragIndex, FragCount: p.FragCount,
			Body: h(p.Body), Encoded: h(p.MustEncode()),
		})
	}

	for _, hc := range []struct{ hop, max uint8 }{{0, 8}, {7, 8}, {8, 8}, {14, 15}, {15, 15}, {0, 0}} {
		p := packet.Packet{Type: packet.TypeData, HopCount: hc.hop, MaxHops: hc.max, ID: id, Dest: dest, Body: []byte("x")}
		in := p.MustEncode()
		out, ok := packet.IncHop(in)
		vec := IncHopVector{In: h(in)}
		if ok {
			vec.Out = h(out)
		}
		v.IncHop = append(v.IncHop, vec)
	}

	for _, n := range []int{100, 229, 600, 3000} {
		body := make([]byte, n)
		for i := range body {
			body[i] = byte(i)
		}
		frags, _ := packet.Fragment(&packet.Packet{Type: packet.TypeData, MaxHops: 8, ID: id, Dest: dest, Body: body}, packet.LoRaMTU)
		fv := FragmentVector{BodyLen: n, MaxSize: packet.LoRaMTU}
		for _, f := range frags {
			fv.Fragments = append(fv.Fragments, h(f.MustEncode()))
		}
		v.Fragments = append(v.Fragments, fv)
	}

	data := (&packet.Packet{Type: packet.TypeData, MaxHops: 8, ID: id, Dest: dest, Body: []byte("air")}).MustEncode()
	v.Frames = append(v.Frames, FrameVector{SenderID: 0x5a, Packet: h(data), Frame: h(append([]byte{0x5a}, data...))})

	ts := time.Unix(1_767_225_600, 0) // 2026-01-01T00:00:00Z
	for i, n := range []byte{1, 100} {
		ident, _ := identity.FromSeed(seed(n))
		v.Identity = append(v.Identity, IdentityVector{
			Seed: h(seed(n)), X25519: h(ident.X[:]), Ed25519: h(ident.Ed[:]),
			DestHash: h(ident.Hash().Bytes()), URI: identity.Contact{Public: ident.Public}.URI(),
		})

		an := announce.Build(ident, ts, announce.AppData{Name: []string{"node-a", ""}[i], Flags: announce.FlagDelegate}, 8)
		an.ID = id // signature does not cover the packet ID
		raw := an.MustEncode()
		v.Announces = append(v.Announces, SignedVector{Seed: h(seed(n)), Packet: h(raw), Valid: true, Comment: "valid announce"})
		bad := append([]byte(nil), raw...)
		bad[len(bad)-1] ^= 1
		v.Announces = append(v.Announces, SignedVector{Seed: h(seed(n)), Packet: h(bad), Valid: false, Comment: "signature bit flipped"})

		rc := announce.BuildReceipt(ident, id, 8).MustEncode()
		v.Receipts = append(v.Receipts, SignedVector{Seed: h(seed(n)), Packet: h(rc), Valid: true, Acked: h(id[:]), Comment: "valid receipt"})
	}
	other, _ := identity.FromSeed(seed(1))
	rc := announce.BuildReceipt(other, id, 8)
	rc.Dest = packet.Hash{1} // claims another destination
	v.Receipts = append(v.Receipts, SignedVector{Seed: h(seed(1)), Packet: h(rc.MustEncode()), Valid: false, Acked: h(id[:]), Comment: "destination does not match signer"})

	for _, s := range []string{"hello", "سلام دنیا", "ساعت ۱۰:۳۰ — «میدان»", "mixed فارسی 😀"} {
		ct, b := textenc.Encode(s)
		v.Text = append(v.Text, TextVector{Text: s, ContentType: ct, Encoded: h(b)})
	}
	v.HostLink = hostLinkVectors()
	for i, known := range []bool{true, false} {
		sender, _ := identity.FromSeed(seed(1))
		recipient, _ := identity.FromSeed(seed(2))
		eph := make([]byte, 32)
		for j := range eph {
			eph[j] = byte(0x40 + j + i)
		}
		pid := packet.ID{0xE2, 0xE0, 1, 2, 3, 4, 5, byte(i)}
		ct, content := textenc.Encode([]string{"سلام از دستگاه دستی", "hello, first contact"}[i])
		in := e2e.Inner{ContentType: ct, Time: time.Unix(1767225600+int64(i), 0), Content: content}
		body, err := e2e.SealWith(bytes.NewReader(eph), sender, recipient.Public, known, pid, in)
		if err != nil {
			panic(err)
		}
		v.E2E = append(v.E2E, E2EVector{
			Pattern: map[bool]string{true: "K", false: "X"}[known], SenderSeed: h(seed(1)), RecipientSeed: h(seed(2)),
			Ephemeral: h(eph), PacketID: h(pid[:]), ContentType: ct, Time: uint32(in.Time.Unix()), Content: h(content), Body: h(body),
		})
	}
	return v
}

func hostLinkVectors() HostLinkVectors {
	var hv HostLinkVectors
	add := func(kind byte, payload []byte) {
		e, err := hostlink.Encode(kind, payload)
		if err != nil {
			panic(err)
		}
		hv.Frames = append(hv.Frames, HostFrameVector{Kind: kind, Payload: h(payload), Encoded: h(e)})
	}
	add(hostlink.KindCommand, hostlink.Command(hostlink.OpHello, 1, nil))
	add(hostlink.KindPacket, []byte{0, 0, 1, 0})
	long := make([]byte, 300) // crosses a 254-byte COBS block
	for i := range long {
		long[i] = byte(i%253 + 1)
	}
	add(hostlink.KindPacket, long)
	zeros := make([]byte, 260)
	add(hostlink.KindTunnel, zeros)
	add(hostlink.KindEvent, []byte{})
	for _, c := range []hostlink.NodeConfig{
		hostlink.DefaultNodeConfig(),
		{Role: hostlink.RoleGateway, Region: 3, Preset: hostlink.PresetLong, FreqHz: 915000000, TxDBm: -3, Name: "سقف-۱ roof", AnnounceMin: 0},
	} {
		hv.Configs = append(hv.Configs, ConfigVector{c.Role, c.Region, c.Preset, c.FreqHz, c.TxDBm, c.Name, c.AnnounceMin, h(c.EncodeTLV())})
	}
	st := hostlink.Status{FirmwareVersion: 1, Role: hostlink.RoleRepeater, Region: 0, Preset: hostlink.PresetBalanced,
		FreqHz: 869525000, TxDBm: 14, ShortID: 0x5a, UptimeS: 86400, Stored: 12, Queued: 2, Neighbours: 4,
		AirUsedMs: 12345, AirBudgetMs: 360000, RxFrames: 1000, TxFrames: 400, BatteryMv: 3950}
	hv.Status = StatusVector{Status: st, Encoded: h(st.Encode())}
	hv.Presets = hostlink.Presets
	hv.Regions = hostlink.Regions
	return hv
}
