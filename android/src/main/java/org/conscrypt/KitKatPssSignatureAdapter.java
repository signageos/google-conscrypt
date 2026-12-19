/*
 * Copyright 2026 The Android Open Source Project
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *      http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.conscrypt;

import java.nio.ByteBuffer;
import java.security.AlgorithmParameters;
import java.security.InvalidAlgorithmParameterException;
import java.security.InvalidKeyException;
import java.security.InvalidParameterException;
import java.security.PrivateKey;
import java.security.PublicKey;
import java.security.Signature;
import java.security.SignatureException;
import java.security.spec.AlgorithmParameterSpec;

/**
 * Lets RSA-PSS parameters be set through {@link Signature} on API 19 and 20, whose
 * {@code Signature} doesn't pass {@code setParameter()} on to a {@code SignatureSpi}.
 */
@Internal
public abstract class KitKatPssSignatureAdapter extends Signature {
    private final OpenSSLSignature.RSAPSSPadding delegate;

    KitKatPssSignatureAdapter(String algorithm, OpenSSLSignature.RSAPSSPadding delegate) {
        super(algorithm);
        this.delegate = delegate;
    }

    @Override
    protected void engineInitVerify(PublicKey publicKey) throws InvalidKeyException {
        delegate.engineInitVerify(publicKey);
    }

    @Override
    protected void engineInitSign(PrivateKey privateKey) throws InvalidKeyException {
        delegate.engineInitSign(privateKey);
    }

    @Override
    protected void engineUpdate(byte b) throws SignatureException {
        delegate.engineUpdate(b);
    }

    @Override
    protected void engineUpdate(byte[] b, int off, int len) throws SignatureException {
        delegate.engineUpdate(b, off, len);
    }

    @Override
    protected void engineUpdate(ByteBuffer input) {
        delegate.engineUpdate(input);
    }

    @Override
    protected byte[] engineSign() throws SignatureException {
        return delegate.engineSign();
    }

    @Override
    protected boolean engineVerify(byte[] sigBytes) throws SignatureException {
        return delegate.engineVerify(sigBytes);
    }

    @Override
    protected void engineSetParameter(AlgorithmParameterSpec params)
            throws InvalidAlgorithmParameterException {
        delegate.engineSetParameter(params);
    }

    // Unsupported, as on API 21 to 23.
    @Override
    protected AlgorithmParameters engineGetParameters() {
        throw new UnsupportedOperationException();
    }

    @Deprecated
    @Override
    protected void engineSetParameter(String param, Object value) throws InvalidParameterException {
        delegate.engineSetParameter(param, value);
    }

    @Deprecated
    @Override
    @SuppressWarnings("InlineMeSuggester")
    protected Object engineGetParameter(String param) throws InvalidParameterException {
        return delegate.engineGetParameter(param);
    }

    public static final class SHA1RSAPSS extends KitKatPssSignatureAdapter {
        public SHA1RSAPSS() {
            super("SHA1withRSA/PSS", new OpenSSLSignature.SHA1RSAPSS());
        }
    }

    public static final class SHA224RSAPSS extends KitKatPssSignatureAdapter {
        public SHA224RSAPSS() {
            super("SHA224withRSA/PSS", new OpenSSLSignature.SHA224RSAPSS());
        }
    }

    public static final class SHA256RSAPSS extends KitKatPssSignatureAdapter {
        public SHA256RSAPSS() {
            super("SHA256withRSA/PSS", new OpenSSLSignature.SHA256RSAPSS());
        }
    }

    public static final class SHA384RSAPSS extends KitKatPssSignatureAdapter {
        public SHA384RSAPSS() {
            super("SHA384withRSA/PSS", new OpenSSLSignature.SHA384RSAPSS());
        }
    }

    public static final class SHA512RSAPSS extends KitKatPssSignatureAdapter {
        public SHA512RSAPSS() {
            super("SHA512withRSA/PSS", new OpenSSLSignature.SHA512RSAPSS());
        }
    }
}
