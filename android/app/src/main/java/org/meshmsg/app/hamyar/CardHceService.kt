// SPDX-License-Identifier: PolyForm-Noncommercial-1.0.0
// Copyright (c) 2026 Aryalleh (https://github.com/Aryalleh)
// Required Notice: keep this header in all copies. Noncommercial use only; see LICENSE and NOTICE. [id: 2aefc1dc-32b4-4cd8-b686-cc0f162fb19c]
package org.meshmsg.app.hamyar

import android.nfc.cardemulation.HostApduService
import android.os.Bundle

/**
 * The phone as a student card over NFC (declared only in the Hamyar build's manifest, src/hamyar). A checker's phone
 * selects our AID and gets this moment's code. The phone must be unlocked (res/xml/hamyar_card_apdu.xml).
 * A phone without a student card answers with a dorm guest's pass valid today, if it holds one (GuestPasses).
 */
class CardHceService : HostApduService() {
    override fun processCommandApdu(apdu: ByteArray, extras: Bundle?): ByteArray =
        CardCodes.answer(apdu, HamyarApi(this).cachedCard) { GuestPasses.nfcCode(this) }

    override fun onDeactivated(reason: Int) {}
}
