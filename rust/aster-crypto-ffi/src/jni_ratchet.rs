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

use crate::ratchet;
use jni::objects::{JByteArray, JClass};
use jni::sys::{jboolean, jbyteArray, jint, jstring, JNI_TRUE};
use jni::JNIEnv;
use rand::rand_core::UnwrapErr;
use rand::rngs::SysRng;
use rand::Rng;
use sha2::{Digest, Sha256};
use zeroize::Zeroizing;

const MAX_RANDOM_LEN: jint = 1024 * 1024;

fn read_bytes<'local>(env: &mut JNIEnv<'local>, array: &JByteArray<'local>) -> Option<Zeroizing<Vec<u8>>> {
    env.convert_byte_array(array).ok().map(Zeroizing::new)
}

fn to_jbytes<'local>(env: &mut JNIEnv<'local>, bytes: &[u8]) -> jbyteArray {
    match env.byte_array_from_slice(bytes) {
        Ok(a) => a.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_org_astermail_android_crypto_CryptoNative_ratchet_1generate_1keypair<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
) -> jbyteArray {
    let pair = ratchet::generate_keypair();
    let mut out = Zeroizing::new(Vec::with_capacity(64));
    out.extend_from_slice(pair.private.as_ref());
    out.extend_from_slice(&pair.public);
    to_jbytes(&mut env, &out)
}

#[no_mangle]
pub extern "system" fn Java_org_astermail_android_crypto_CryptoNative_ratchet_1session_1init<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    local_private: JByteArray<'local>,
    remote_public: JByteArray<'local>,
    is_initiator: jboolean,
) -> jbyteArray {
    let local = match read_bytes(&mut env, &local_private) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let remote = match read_bytes(&mut env, &remote_public) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    match ratchet::session_init(&local, &remote, is_initiator == JNI_TRUE) {
        Ok(state) => {
            let bytes = Zeroizing::new(ratchet::serialize_state(&state));
            to_jbytes(&mut env, &bytes)
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_org_astermail_android_crypto_CryptoNative_ratchet_1encrypt<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    session_state: JByteArray<'local>,
    plaintext: JByteArray<'local>,
) -> jbyteArray {
    let state_bytes = match read_bytes(&mut env, &session_state) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let plain = match read_bytes(&mut env, &plaintext) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let mut state = match ratchet::deserialize_state(&state_bytes) {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };
    match ratchet::encrypt(&mut state, &plain) {
        Ok(envelope) => {
            let new_state = Zeroizing::new(ratchet::serialize_state(&state));
            let out = Zeroizing::new(ratchet::join_state_and_payload(&new_state, &envelope));
            to_jbytes(&mut env, &out)
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_org_astermail_android_crypto_CryptoNative_ratchet_1decrypt<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    session_state: JByteArray<'local>,
    envelope: JByteArray<'local>,
) -> jbyteArray {
    let state_bytes = match read_bytes(&mut env, &session_state) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let env_bytes = match read_bytes(&mut env, &envelope) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let mut state = match ratchet::deserialize_state(&state_bytes) {
        Ok(s) => s,
        Err(_) => return std::ptr::null_mut(),
    };
    match ratchet::decrypt(&mut state, &env_bytes) {
        Ok(plain) => {
            let plain = Zeroizing::new(plain);
            let new_state = Zeroizing::new(ratchet::serialize_state(&state));
            let out = Zeroizing::new(ratchet::join_state_and_payload(&new_state, &plain));
            to_jbytes(&mut env, &out)
        }
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_org_astermail_android_crypto_CryptoNative_sha256_1hex<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    input: JByteArray<'local>,
) -> jstring {
    let bytes = match read_bytes(&mut env, &input) {
        Some(b) => b,
        None => return std::ptr::null_mut(),
    };
    let digest = Sha256::digest(bytes.as_slice());
    let hex: String = digest.iter().map(|b| format!("{:02x}", b)).collect();
    match env.new_string(hex) {
        Ok(s) => s.into_raw(),
        Err(_) => std::ptr::null_mut(),
    }
}

#[no_mangle]
pub extern "system" fn Java_org_astermail_android_crypto_CryptoNative_random_1bytes<'local>(
    mut env: JNIEnv<'local>,
    _class: JClass<'local>,
    length: jint,
) -> jbyteArray {
    if length <= 0 || length > MAX_RANDOM_LEN {
        return std::ptr::null_mut();
    }
    let mut out = Zeroizing::new(vec![0u8; length as usize]);
    UnwrapErr(SysRng).fill_bytes(&mut out);
    to_jbytes(&mut env, &out)
}
