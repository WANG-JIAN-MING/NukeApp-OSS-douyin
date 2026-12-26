import type { Endpoints, Methods, Notification } from "./protocol";

/** A failed call; code is an error code of docs/05 section 7, or PROTOCOL when the call never reached an endpoint. */
export class BridgeFailure extends Error {
  constructor(readonly code: string, message: string) {
    super(message);
  }
}

export interface Bridge {
  call<M extends keyof Methods>(method: M, params: Methods[M][0]): Promise<Methods[M][1]>;
  /** Sends without waiting for an answer, which never comes. */
  tell(method: "ui.haptic", params: { toggle: boolean }): void;
  on(method: Notification, listener: (params: unknown) => void): () => void;
}

interface Pending { resolve(value: unknown): void; reject(error: BridgeFailure): void; timer: ReturnType<typeof setTimeout> }

/** JSON-RPC 2.0 over `post`; the container hands every incoming message to `receive`. */
export function createBridge(post: (json: string) => void, timeoutMs = 15000): Bridge & { receive(message: unknown): void } {
  const pending = new Map<number, Pending>();
  const listeners = new Map<string, Set<(params: unknown) => void>>();
  let nextId = 1;

  return {
    call: (method, params) =>
      new Promise<never>((resolve, reject) => {
        const id = nextId++;
        const timer = setTimeout(() => {
          pending.delete(id);
          reject(new BridgeFailure("TIMEOUT", `No answer to ${method}`));
        }, timeoutMs);
        pending.set(id, { resolve: resolve as (value: unknown) => void, reject, timer });
        try {
          post(JSON.stringify({ jsonrpc: "2.0", id, method, params }));
        } catch (e) {
          clearTimeout(timer);
          pending.delete(id);
          reject(new BridgeFailure("PROTOCOL", e instanceof Error ? e.message : String(e)));
        }
      }),

    tell(method, params) {
      try {
        post(JSON.stringify({ jsonrpc: "2.0", method, params }));
      } catch {
        // Nobody waits for it.
      }
    },

    on(method, listener) {
      const set = listeners.get(method) ?? new Set();
      listeners.set(method, set.add(listener));
      return () => void set.delete(listener);
    },

    receive(message) {
      if (typeof message !== "object" || message === null) return;
      const m = message as { id?: unknown; method?: unknown; params?: unknown; result?: unknown; error?: { message?: string; data?: { code?: string } } };
      if (typeof m.method === "string") {
        listeners.get(m.method)?.forEach((listener) => listener(m.params));
        return;
      }
      const call = typeof m.id === "number" ? pending.get(m.id) : undefined;
      if (!call) return;
      pending.delete(m.id as number);
      clearTimeout(call.timer);
      if (m.error) call.reject(new BridgeFailure(m.error.data?.code ?? "PROTOCOL", m.error.message ?? "Unknown error"));
      else call.resolve(m.result);
    },
  };
}

/** Calls a management endpoint. */
export function endpoint<E extends keyof Endpoints>(bridge: Bridge, id: E, input: Endpoints[E][0]): Promise<Endpoints[E][1]> {
  return bridge.call("cap.call", { id, input }) as Promise<Endpoints[E][1]>;
}
