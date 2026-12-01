// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]

//go:build !linux

package node

import (
	"errors"
	"io"
)

// OpenSerial is only implemented on Linux so far; other platforms attach a
// node with AttachLoRa and their own PortOpener.
func OpenSerial(path string) (io.ReadWriteCloser, error) {
	return nil, errors.New("serial ports are not supported on this platform yet")
}
