package com.example.core

import org.junit.Assert.*
import org.junit.Test

class IncomingCallAlertPolicyTest {
    @Test fun recipientAndLegacyPairMustMatch(){
        assertTrue(IncomingCallAlertPolicy.validRecipient("alice","bob","alice_bob","call_1",null))
        assertTrue(IncomingCallAlertPolicy.validRecipient("alice","bob","alice_bob","call_1","alice"))
        assertFalse(IncomingCallAlertPolicy.validRecipient("eve","bob","alice_bob","call_1",null))
        assertFalse(IncomingCallAlertPolicy.validRecipient("alice","bob","alice_bob","call_1","eve"))
        assertFalse(IncomingCallAlertPolicy.validRecipient("alice","bob","alice_bob","../call","alice"))
    }
    @Test fun onlyFreshRingingVoiceSessionMayWakeScreen(){
        fun matches(status:String,kind:String="audio",created:Long=100_000L,receiver:String="alice")=
            IncomingCallAlertPolicy.matchesSession("alice","bob","alice_bob",receiver,"bob","alice_bob",
                listOf("alice","bob"),kind,status,created,150_000L)
        assertTrue(matches("ringing"))
        assertFalse(matches("accepted"))
        assertFalse(matches("cancelled"))
        assertFalse(matches("ringing","video"))
        assertFalse(matches("ringing",created=1L))
        assertFalse(matches("ringing",receiver="eve"))
    }
    @Test fun legacyPushNameIsKeptWithoutGenericTitle(){
        assertEquals("Ravi",IncomingCallAlertPolicy.callerName(null,"Incoming voice call","Ravi is calling you"))
        assertEquals("Ravi",IncomingCallAlertPolicy.callerName("Ravi","For You",""))
    }
}
