const express = require("express");
const { createLinter, loadTextlintrc } = require("textlint");
const path = require("path");
const { parseArgs } = require("util");
const process = require("node:process");

const options = {
  address: {
    type: "string",
    short: "a",
    default: "127.0.0.1",
  },
  port: {
    type: "string",
    short: "p",
    default: "4000",
  },
  help: {
    type: "boolean",
    short: "h",
    default: false,
  },
};

function showHelp() {
  console.log(`
Usage: node server.js [options]

Options:
  -p, --port <number>   Port number to listen on (default: 4000)
  -a, --address <address>  Network address to bind to (default: 127.0.0.1)
  -h, --help            Show this help message
`);
}

let address;
let port;

try {
  const { values } = parseArgs({ options, strict: true });
  if (values.help) {
    showHelp();
    process.exit(0);
  }
  address = values.address;
  port = parseInt(values.port, 10);
  if (isNaN(port) || port <= 0 || port > 65535) {
    throw new Error(`Invalid port number: ${values.port}`);
  }
} catch (error) {
  console.error(`[textlint-server] Error: ${error.message}`);
  showHelp();
  process.exit(1);
}

const app = express();
app.use(express.json());

const linterContext = {
  linter: null,
  descriptor: null,
};

app.get("/config", (_req, res) => {
  res.json(linterContext.descriptor || {});
});

app.post("/config", async (req, res) => {
  try {
    const { baseDirectory } = req.body;
    console.log(req.body);
    console.log(baseDirectory);
    if (!baseDirectory) {
      return res
        .status(400)
        .json({ error: "Missing 'baseDirectory' in request body" });
    }

    const resolvedBaseDir = path.resolve(baseDirectory);
    const loadOptions = {
      configFilePath: path.join(resolvedBaseDir, ".textlintrc"),
      node_modulesDir: path.join(resolvedBaseDir, "node_modules"),
    };

    const descriptor = await loadTextlintrc(loadOptions);
    const linter = createLinter({ descriptor });

    linterContext.descriptor = descriptor;
    linterContext.linter = linter;

    console.log(
      `[textlint-server] Linter successfully initialized via file load. configFilePath: ${resolvedBaseDir}`,
    );

    res.json({
      message: "Linter created successfully",
      descriptor: linterContext.descriptor,
    });
  } catch (error) {
    console.error("[textlint-server] Failed to create linter:", error);
    res.status(500).json({ error: error.message });
  }
});

app.post("/lint", async (req, res) => {
  try {
    if (!linterContext.linter) {
      return res.status(400).json({
        error:
          "Linter is not initialized. Please configure the server via POST /config first.",
      });
    }

    const { text } = req.body;
    if (text === undefined) {
      return res.status(400).json({ error: "Missing 'text' in request body" });
    }

    const results = await linterContext.linter.lintText(text, "segment.txt");
    res.json([results]);
  } catch (error) {
    console.error("[textlint-server] Lint Error:", error);
    res.status(500).json({ error: error.message });
  }
});

app.listen(port, address, () => {
  console.log(`[textlint-server] Running on http://${address}:${port}`);
  console.log("[textlint-server] Awaiting initial configuration...");
});
