# Voice call TURN relay

The Android voice-call client retrieves ICE/TURN server credentials from the Metered credential endpoint at runtime. The free-plan request uses the default relay region; do not append a region override. The credential-scoped API key is supplied to the signed Android build through the `METERED_TURN_API_KEY` GitHub Actions secret.
