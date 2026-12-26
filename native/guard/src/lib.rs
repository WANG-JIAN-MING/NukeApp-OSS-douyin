//! Tells whether an APK is the one that this project signed (docs/04 section 9). It stops copies that were changed and
//! signed again; whoever builds from source or patches this library gets around it.
#![no_std]

extern crate alloc;
#[cfg(test)]
extern crate std;

mod apk;
mod rsa;
mod sha256;
mod zip;

#[cfg(all(feature = "jni", target_os = "android"))]
mod jni;

pub use sha256::Digest;
pub use zip::entry;

/// SHA-256 of the certificate that signs releases, as `apksigner verify --print-certs` shows it.
pub const CERTIFICATE: Digest = [
    0x97, 0xf9, 0xa0, 0xbc, 0xd2, 0xb6, 0x3b, 0xc9, 0x27, 0x9f, 0xd4, 0xf6, 0x41, 0x54, 0xf5, 0xb7, 0xe6, 0x14, 0xd8, 0xc2, 0x4c, 0xac,
    0xc1, 0x08, 0x13, 0x8b, 0x10, 0x3a, 0x71, 0x31, 0xcb, 0x94,
];

/// Whether `apk` is whole and signed with the key of `certificate`; the error says what is wrong.
pub fn check(apk: &[u8], certificate: &Digest) -> Result<(), &'static str> {
    apk::check(apk, certificate)
}
