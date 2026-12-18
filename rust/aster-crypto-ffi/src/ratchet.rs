//
// Aster Communications Inc.
//
// Copyright (c) 2026 Aster Communications Inc.
//
// This file is part of this project.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//

use aes_gcm::aead::{Aead, KeyInit, Nonce, Payload};
use aes_gcm::{Aes256Gcm, Key};
use hkdf::Hkdf;
use hmac::{Hmac, Mac};
use rand::rand_core::UnwrapErr;
use rand::rngs::SysRng;
use rand::Rng;
use sha2::Sha256;
use x25519_dalek::{PublicKey, StaticSecret};
use zeroize::{Zeroize, Zeroizing};

pub const STATE_VERSION: u8 = 1;
pub const ENVELOPE_VERSION: u8 = 1;
pub const KEY_LEN: usize = 32;
pub const NONCE_LEN: usize = 12;
pub const MAX_SKIP: u32 = 256;
pub const MAX_STORED_SKIPPED: usize = 64;

const ROOT_INFO: &[u8] = b"aster-messages-lock-root-v1";
const INIT_TO_RESP_INFO: &[u8] = b"aster-messages-lock-i2r-v1";
const RESP_TO_INIT_INFO: &[u8] = b"aster-messages-lock-r2i-v1";
const STATE_LEN_FIXED: usize = 1 + KEY_LEN + KEY_LEN + 4 + 4 + 2;
const SKIPPED_ENTRY_LEN: usize = 4 + KEY_LEN;

type HmacSha256 = Hmac<Sha256>;

#[derive(Debug, PartialEq, Eq)]
pub enum RatchetError {
    InvalidKey,
    InvalidState,
    InvalidEnvelope,
    TooFarAhead,
    Replay,
    Crypto,
}

pub struct KeyPair {
    pub private: Zeroizing<[u8; KEY_LEN]>,
    pub public: [u8; KEY_LEN],
}

pub fn generate_keypair() -> KeyPair {
    let secret = StaticSecret::random_from_rng(&mut UnwrapErr(SysRng));
    let public = PublicKey::from(&secret);
    KeyPair {
        private: Zeroizing::new(secret.to_bytes()),
        public: public.to_bytes(),
    }
}

#[derive(Clone)]
pub struct SessionState {
    pub send_chain: Zeroizing<[u8; KEY_LEN]>,
    pub recv_chain: Zeroizing<[u8; KEY_LEN]>,
    pub send_counter: u32,
    pub recv_counter: u32,
    pub skipped: Vec<(u32, Zeroizing<[u8; KEY_LEN]>)>,
}

impl Drop for SessionState {
    fn drop(&mut self) {
        self.send_counter = 0;
        self.recv_counter = 0;
    }
}

fn to_key(bytes: &[u8]) -> Result<[u8; KEY_LEN], RatchetError> {
    if bytes.len() != KEY_LEN {
        return Err(RatchetError::InvalidKey);
    }
    let mut out = [0u8; KEY_LEN];
    out.copy_from_slice(bytes);
    Ok(out)
}

fn hkdf_expand(ikm: &[u8], info: &[u8]) -> Result<Zeroizing<[u8; KEY_LEN]>, RatchetError> {
    let hk = Hkdf::<Sha256>::new(Some(b"aster-messages-lock-salt-v1"), ikm);
    let mut out = Zeroizing::new([0u8; KEY_LEN]);
    hk.expand(info, out.as_mut())
        .map_err(|_| RatchetError::Crypto)?;
    Ok(out)
}

pub fn session_init(
    local_private: &[u8],
    remote_public: &[u8],
    is_initiator: bool,
) -> Result<SessionState, RatchetError> {
    let local = StaticSecret::from(to_key(local_private)?);
    let remote = PublicKey::from(to_key(remote_public)?);
    let shared = local.diffie_hellman(&remote);
    if !bool::from(shared.was_contributory()) {
        return Err(RatchetError::InvalidKey);
    }
    let root = hkdf_expand(shared.as_bytes(), ROOT_INFO)?;
    let i2r = hkdf_expand(root.as_ref(), INIT_TO_RESP_INFO)?;
    let r2i = hkdf_expand(root.as_ref(), RESP_TO_INIT_INFO)?;
    let (send_chain, recv_chain) = if is_initiator { (i2r, r2i) } else { (r2i, i2r) };
    Ok(SessionState {
        send_chain,
        recv_chain,
        send_counter: 0,
        recv_counter: 0,
        skipped: Vec::new(),
    })
}

fn chain_step(chain: &[u8; KEY_LEN]) -> Result<(Zeroizing<[u8; KEY_LEN]>, Zeroizing<[u8; KEY_LEN]>), RatchetError> {
    let mut mac = <HmacSha256 as KeyInit>::new_from_slice(chain).map_err(|_| RatchetError::Crypto)?;
    mac.update(&[0x01]);
    let message_key = Zeroizing::new(to_key(&mac.finalize().into_bytes())?);
    let mut mac = <HmacSha256 as KeyInit>::new_from_slice(chain).map_err(|_| RatchetError::Crypto)?;
    mac.update(&[0x02]);
    let next_chain = Zeroizing::new(to_key(&mac.finalize().into_bytes())?);
    Ok((message_key, next_chain))
}

fn envelope_aad(counter: u32) -> [u8; 5] {
    let mut aad = [0u8; 5];
    aad[0] = ENVELOPE_VERSION;
    aad[1..5].copy_from_slice(&counter.to_be_bytes());
    aad
}

pub fn encrypt(state: &mut SessionState, plaintext: &[u8]) -> Result<Vec<u8>, RatchetError> {
    let counter = state.send_counter;
    let (message_key, next_chain) = chain_step(&state.send_chain)?;
    let mut nonce_bytes = [0u8; NONCE_LEN];
    UnwrapErr(SysRng).fill_bytes(&mut nonce_bytes);
    let cipher = Aes256Gcm::new(Key::<Aes256Gcm>::cast_from_core(&message_key));
    let aad = envelope_aad(counter);
    let ciphertext = cipher
        .encrypt(
            &Nonce::<Aes256Gcm>::from(nonce_bytes),
            Payload { msg: plaintext, aad: &aad },
        )
        .map_err(|_| RatchetError::Crypto)?;
    state.send_chain = next_chain;
    state.send_counter = counter.checked_add(1).ok_or(RatchetError::Crypto)?;
    let mut out = Vec::with_capacity(5 + NONCE_LEN + ciphertext.len());
    out.extend_from_slice(&aad);
    out.extend_from_slice(&nonce_bytes);
    out.extend_from_slice(&ciphertext);
    Ok(out)
}

fn take_skipped(state: &mut SessionState, counter: u32) -> Option<Zeroizing<[u8; KEY_LEN]>> {
    let idx = state.skipped.iter().position(|(c, _)| *c == counter)?;
    let (_, key) = state.skipped.remove(idx);
    Some(key)
}

fn message_key_for(state: &mut SessionState, counter: u32) -> Result<Zeroizing<[u8; KEY_LEN]>, RatchetError> {
    if counter < state.recv_counter {
        return take_skipped(state, counter).ok_or(RatchetError::Replay);
    }
    if counter - state.recv_counter > MAX_SKIP {
        return Err(RatchetError::TooFarAhead);
    }
    while state.recv_counter < counter {
        let (skipped_key, next_chain) = chain_step(&state.recv_chain)?;
        state.skipped.push((state.recv_counter, skipped_key));
        if state.skipped.len() > MAX_STORED_SKIPPED {
            state.skipped.remove(0);
        }
        state.recv_chain = next_chain;
        state.recv_counter += 1;
    }
    let (message_key, next_chain) = chain_step(&state.recv_chain)?;
    state.recv_chain = next_chain;
    state.recv_counter = counter.checked_add(1).ok_or(RatchetError::Crypto)?;
    Ok(message_key)
}

pub fn decrypt(state: &mut SessionState, envelope: &[u8]) -> Result<Vec<u8>, RatchetError> {
    if envelope.len() < 5 + NONCE_LEN + 16 || envelope[0] != ENVELOPE_VERSION {
        return Err(RatchetError::InvalidEnvelope);
    }
    let mut counter_bytes = [0u8; 4];
    counter_bytes.copy_from_slice(&envelope[1..5]);
    let counter = u32::from_be_bytes(counter_bytes);
    let nonce: &Nonce<Aes256Gcm> = envelope[5..5 + NONCE_LEN].try_into().map_err(|_| RatchetError::InvalidEnvelope)?;
    let ciphertext = &envelope[5 + NONCE_LEN..];
    let aad = envelope_aad(counter);
    let snapshot = state.clone();
    let message_key = match message_key_for(state, counter) {
        Ok(k) => k,
        Err(e) => {
            *state = snapshot;
            return Err(e);
        }
    };
    let cipher = Aes256Gcm::new(Key::<Aes256Gcm>::cast_from_core(&message_key));
    match cipher.decrypt(nonce, Payload { msg: ciphertext, aad: &aad }) {
        Ok(plaintext) => Ok(plaintext),
        Err(_) => {
            *state = snapshot;
            Err(RatchetError::Crypto)
        }
    }
}

pub fn serialize_state(state: &SessionState) -> Vec<u8> {
    let mut out = Vec::with_capacity(STATE_LEN_FIXED + state.skipped.len() * SKIPPED_ENTRY_LEN);
    out.push(STATE_VERSION);
    out.extend_from_slice(state.send_chain.as_ref());
    out.extend_from_slice(state.recv_chain.as_ref());
    out.extend_from_slice(&state.send_counter.to_be_bytes());
    out.extend_from_slice(&state.recv_counter.to_be_bytes());
    out.extend_from_slice(&(state.skipped.len() as u16).to_be_bytes());
    for (counter, key) in &state.skipped {
        out.extend_from_slice(&counter.to_be_bytes());
        out.extend_from_slice(key.as_ref());
    }
    out
}

pub fn deserialize_state(bytes: &[u8]) -> Result<SessionState, RatchetError> {
    if bytes.len() < STATE_LEN_FIXED || bytes[0] != STATE_VERSION {
        return Err(RatchetError::InvalidState);
    }
    let mut offset = 1;
    let send_chain = Zeroizing::new(to_key(&bytes[offset..offset + KEY_LEN]).map_err(|_| RatchetError::InvalidState)?);
    offset += KEY_LEN;
    let recv_chain = Zeroizing::new(to_key(&bytes[offset..offset + KEY_LEN]).map_err(|_| RatchetError::InvalidState)?);
    offset += KEY_LEN;
    let mut u32_buf = [0u8; 4];
    u32_buf.copy_from_slice(&bytes[offset..offset + 4]);
    let send_counter = u32::from_be_bytes(u32_buf);
    offset += 4;
    u32_buf.copy_from_slice(&bytes[offset..offset + 4]);
    let recv_counter = u32::from_be_bytes(u32_buf);
    offset += 4;
    let mut u16_buf = [0u8; 2];
    u16_buf.copy_from_slice(&bytes[offset..offset + 2]);
    let skipped_len = u16::from_be_bytes(u16_buf) as usize;
    offset += 2;
    if skipped_len > MAX_STORED_SKIPPED || bytes.len() != offset + skipped_len * SKIPPED_ENTRY_LEN {
        return Err(RatchetError::InvalidState);
    }
    let mut skipped = Vec::with_capacity(skipped_len);
    for _ in 0..skipped_len {
        u32_buf.copy_from_slice(&bytes[offset..offset + 4]);
        offset += 4;
        let key = Zeroizing::new(to_key(&bytes[offset..offset + KEY_LEN]).map_err(|_| RatchetError::InvalidState)?);
        offset += KEY_LEN;
        skipped.push((u32::from_be_bytes(u32_buf), key));
    }
    Ok(SessionState {
        send_chain,
        recv_chain,
        send_counter,
        recv_counter,
        skipped,
    })
}

pub fn wipe(bytes: &mut Vec<u8>) {
    bytes.zeroize();
}

pub fn join_state_and_payload(state: &[u8], payload: &[u8]) -> Vec<u8> {
    let mut out = Vec::with_capacity(4 + state.len() + payload.len());
    out.extend_from_slice(&(state.len() as u32).to_be_bytes());
    out.extend_from_slice(state);
    out.extend_from_slice(payload);
    out
}

#[cfg(test)]
mod tests {
    use super::*;

    #[test]
    fn state_is_length_prefixed_before_the_payload() {
        let joined = join_state_and_payload(b"state", b"payload");
        assert_eq!(joined, b"\x00\x00\x00\x05statepayload");
        assert_eq!(join_state_and_payload(b"", b""), [0, 0, 0, 0]);
    }

    fn pair() -> (SessionState, SessionState) {
        let a = generate_keypair();
        let b = generate_keypair();
        let sa = session_init(a.private.as_ref(), &b.public, true).unwrap();
        let sb = session_init(b.private.as_ref(), &a.public, false).unwrap();
        (sa, sb)
    }

    #[test]
    fn round_trip_both_directions() {
        let (mut a, mut b) = pair();
        let env = encrypt(&mut a, b"hello from a").unwrap();
        assert_eq!(decrypt(&mut b, &env).unwrap(), b"hello from a");
        let env = encrypt(&mut b, b"hello from b").unwrap();
        assert_eq!(decrypt(&mut a, &env).unwrap(), b"hello from b");
    }

    #[test]
    fn envelope_carries_no_plaintext() {
        let (mut a, _) = pair();
        let env = encrypt(&mut a, b"secret body text").unwrap();
        assert!(!env.windows(6).any(|w| w == b"secret"));
    }

    #[test]
    fn out_of_order_and_replay() {
        let (mut a, mut b) = pair();
        let e0 = encrypt(&mut a, b"zero").unwrap();
        let e1 = encrypt(&mut a, b"one").unwrap();
        let e2 = encrypt(&mut a, b"two").unwrap();
        assert_eq!(decrypt(&mut b, &e2).unwrap(), b"two");
        assert_eq!(decrypt(&mut b, &e0).unwrap(), b"zero");
        assert_eq!(decrypt(&mut b, &e0), Err(RatchetError::Replay));
        assert_eq!(decrypt(&mut b, &e1).unwrap(), b"one");
    }

    #[test]
    fn tampered_envelope_rejected_and_state_unchanged() {
        let (mut a, mut b) = pair();
        let mut env = encrypt(&mut a, b"payload").unwrap();
        let before = serialize_state(&b);
        let last = env.len() - 1;
        env[last] ^= 0x01;
        assert_eq!(decrypt(&mut b, &env), Err(RatchetError::Crypto));
        assert_eq!(serialize_state(&b), before);
    }

    #[test]
    fn state_serialization_round_trip() {
        let (mut a, mut b) = pair();
        let e0 = encrypt(&mut a, b"zero").unwrap();
        let e1 = encrypt(&mut a, b"one").unwrap();
        decrypt(&mut b, &e1).unwrap();
        let bytes = serialize_state(&b);
        let mut restored = deserialize_state(&bytes).unwrap();
        assert_eq!(decrypt(&mut restored, &e0).unwrap(), b"zero");
    }

    #[test]
    fn rejects_bad_keys() {
        assert_eq!(session_init(&[0u8; 31], &[1u8; 32], true).err(), Some(RatchetError::InvalidKey));
        assert_eq!(session_init(&[7u8; 32], &[0u8; 32], true).err(), Some(RatchetError::InvalidKey));
    }
}
