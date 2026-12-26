//! The Zygisk entry (docs/04 section 7). Everything but the ABI and JNI parts also runs on the build machine, for tests.
#![cfg_attr(target_os = "android", no_std)]
#![cfg_attr(not(target_os = "android"), allow(dead_code))]

extern crate alloc;

mod artifacts;
mod payload;
mod record;
mod scope;
mod starts;
mod sys;

#[cfg(target_os = "android")]
mod abi;
#[cfg(target_os = "android")]
mod jni;
#[cfg(target_os = "android")]
mod module;

/// Allocates with malloc.
#[cfg(target_os = "android")]
struct Malloc;

// SAFETY: posix_memalign and free are an allocator; a failure is null, as the trait wants it.
#[cfg(target_os = "android")]
unsafe impl core::alloc::GlobalAlloc for Malloc {
    unsafe fn alloc(&self, layout: core::alloc::Layout) -> *mut u8 {
        let mut memory = core::ptr::null_mut();
        // SAFETY: the alignment is a power of two, and at least the size of a pointer here.
        let failed = unsafe { libc::posix_memalign(&mut memory, layout.align().max(size_of::<usize>()), layout.size()) } != 0;
        if failed { core::ptr::null_mut() } else { memory.cast() }
    }

    unsafe fn dealloc(&self, memory: *mut u8, _: core::alloc::Layout) {
        // SAFETY: it came from alloc.
        unsafe { libc::free(memory.cast()) }
    }
}

#[cfg(target_os = "android")]
#[global_allocator]
static ALLOCATOR: Malloc = Malloc;

#[cfg(target_os = "android")]
#[panic_handler]
fn panic(_: &core::panic::PanicInfo) -> ! {
    // SAFETY: it has no conditions.
    unsafe { libc::abort() }
}
