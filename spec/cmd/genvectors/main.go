// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]

// Command genvectors prints spec/test-vectors/vectors.json.
package main

import (
	"encoding/json"
	"os"

	"github.com/Aryalleh/mesh-msg/spec"
)

func main() {
	enc := json.NewEncoder(os.Stdout)
	enc.SetIndent("", "  ")
	enc.SetEscapeHTML(false)
	if err := enc.Encode(spec.Generate()); err != nil {
		panic(err)
	}
}
