package com.hackcroma.blockchain.domain;

import java.io.IOException;

/** Puerto de salida: una autoridad de sellado de tiempo RFC 3161. Solo recibe el hash, nunca datos. */
public interface Tsa {

    /** Manda la TimeStampReq (DER) y devuelve la TimeStampResp (DER). Cualquier falla de red es IOException. */
    byte[] sellar(byte[] solicitud) throws IOException;

    /** A dónde se manda, para guardarlo junto al sello. */
    String url();
}
