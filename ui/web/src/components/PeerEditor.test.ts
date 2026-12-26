import { expect, test } from "vitest";
import { peerRows } from "./PeerEditor";

const peers = [{ id: "0:1:1:2", name: "Alice", group: false }, { id: "0:1:1:3", name: "Bob", group: false }, { id: "7", name: "Family", group: true }];
const names = (rows: { name: string }[]) => rows.map((r) => r.name);

test("the chosen come first, also those that are gone", () => {
  expect(names(peerRows(peers, ["0:1:1:3", "0:1:1:9"], true, ""))).toEqual(["Bob", "0:1:1:9", "Alice", "Family"]);
  expect(peerRows(peers, ["0:1:1:9"], true, "")[0]).toMatchObject({ known: false, group: false });
});

test("without groups there are only friends", () => {
  expect(names(peerRows(peers, [], false, ""))).toEqual(["Alice", "Bob"]);
});

test("the search ignores case", () => {
  expect(names(peerRows(peers, [], true, " FAM"))).toEqual(["Family"]);
});
