// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]

//go:build !linux || android

package blemesh

import (
	"context"

	"github.com/Aryalleh/mesh-msg/core/node"
)

// Run is Linux only (BlueZ); elsewhere meshd has no Bluetooth.
func Run(ctx context.Context, n *node.Node, logf func(string, ...any)) {
	logf("bluetooth: only on Linux for now")
	<-ctx.Done()
}
