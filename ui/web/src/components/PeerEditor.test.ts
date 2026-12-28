import { expect, test } from "vitest";
import { entriesOf, numbersOf, peerRows } from "./PeerEditor";

const peers = [{ id: "0:1:1:2", name: "Alice", group: false, streakDays: 0 }, { id: "0:1:1:3", name: "Bob", group: false, streakDays: 0 }, { id: "7", name: "Family", group: true, streakDays: 0 }];
const names = (rows: { name: string }[]) => rows.map((r) => r.name);

test("the chosen come first, also those that are gone", () => {
  expect(names(peerRows(peers, ["0:1:1:3", "0:1:1:9"], true, ""))).toEqual(["Bob", "0:1:1:9", "Alice", "Family"]);
  expect(peerRows(peers, ["0:1:1:9"], true, "")[0]).toMatchObject({ known: false, group: false, streakDays: 0 });
});

test("without groups there are only friends", () => {
  expect(names(peerRows(peers, [], false, ""))).toEqual(["Alice", "Bob"]);
});

test("the search ignores case", () => {
  expect(names(peerRows(peers, [], true, " FAM"))).toEqual(["Family"]);
});

test("numbers become entries and back", () => {
  expect(numbersOf(["*=7", "0:1:1:3=120"])).toEqual({ "*": "7", "0:1:1:3": "120" });
  expect(entriesOf({ "*": " 7 ", "0:1:1:3": "", "7": "007" }, 0, 99)).toEqual(expect.arrayContaining(["*=7", "7=7"]));
  expect(entriesOf({ "*": "100" }, 0, 99)).toBeNull();
  expect(entriesOf({ "*": "-1" }, 0, 99)).toBeNull();
  expect(entriesOf({ "*": "x" }, 0, 99)).toBeNull();
});
