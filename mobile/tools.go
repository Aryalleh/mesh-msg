// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]

//go:build tools

package meshcore

// Keeps golang.org/x/mobile in go.mod so `gomobile bind` uses a pinned version.
import _ "golang.org/x/mobile/bind"
