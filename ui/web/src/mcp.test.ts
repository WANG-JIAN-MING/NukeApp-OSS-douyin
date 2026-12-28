import { expect, test } from "vitest";
import { clientConfig, parsePeers } from "./mcp";

test("conversations are read line by line", () => {
  expect(parsePeers("")).toEqual({ peers: null });
  expect(parsePeers(" \n ")).toEqual({ peers: null });
  expect(parsePeers("12345\n\n 0:1:10001:10002 \n12345")).toEqual({ peers: [{ type: "GROUP", id: "12345" }, { type: "FRIEND", id: "0:1:10001:10002" }] });
  for (const wrong of ["abc", "12 34", "0:", "-1", "0:1:a:b"]) expect(parsePeers(`1\n${wrong}`)).toEqual({ wrong });
});

test("the configuration can be pasted", () => {
  const server = (addresses: string[]) => JSON.parse(clientConfig({ lan: addresses.length > 0, addresses, port: 9000 }, "nuke_a_b")).mcpServers.nuke;
  expect(server([])).toEqual({ type: "http", url: "http://127.0.0.1:9000/mcp", headers: { Authorization: "Bearer nuke_a_b" } });
  expect(server(["192.168.1.5", "10.0.0.2"]).url).toBe("http://192.168.1.5:9000/mcp");
});
