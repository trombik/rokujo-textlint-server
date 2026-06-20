# rokujo-textlint-server

A lightweight HTTP server that provides dynamic [textlint](https://textlint.org/) linting services for [OmegaT](https://omegat.org/).
It automatically loads the target OmegaT project's `.textlintrc` configuration.

`textlint` is a monolingual linting program written in JavaScript.
With the server and an OmegaT script, you can integrate `textlint` into OmegaT'.

`textlint.groovy` script is a script that registers [an issue provider](https://omegat.sourceforge.io/javadoc-standard/org/omegat/gui/issues/IIssueProvider.html) and provides a native check interface.

![Screenshot of OmegaT's Check issues dialog](assets/check_issues_dialog.png)

As `textlint` rules for projects are per project, you can easily use different rules for different projects.

## Table of Contents

<!-- vim-markdown-toc GFM -->

* [Prerequisites](#prerequisites)
* [Installation](#installation)
* [Usage](#usage)
    * [Command Line Options](#command-line-options)
* [Successful Log Messages](#successful-log-messages)
* [License](#license)
* [Development](#development)

<!-- vim-markdown-toc -->

## Prerequisites

* OmegaT (see [Install OmegaT](https://omegat.org/install))
* Node.js (v18.3.0 or higher) and npm (see [Downloading and installing Node.js and npm](https://docs.npmjs.com/downloading-and-installing-node-js-and-npm))
* git (see [Git - Install](https://git-scm.com/install/))

## Installation

Clone this repository to your local machine and install the dependencies:

```console
git clone https://github.com/trombik/rokujo-textlint-server.git
cd rokujo-textlint-server
npm install
```

Copy [`textlint.groovy`](textlint.groovy) to `application_start` directory.
The path to the directory varies on platform and how you installed OmegaT.
On Unix-like systems, it is often `~/.omegat/script/application_startup`.

See [Application Folder](https://omegat.sourceforge.io/manual-standard/en/chapter.appendices.html#application.folder).

```console
cp textlint.groovy ~/.omegat/script/application_startup/
```

## Usage

To use the `textlint` issue provider, one needs:

* a running server (`server.js`)
* textlint rules under the project directory
* `.textlintrc` file under the project directory

> [!IMPORTANT]
> The server is intended for a single project. Do NOT open multiple projects at
> the same time.

```console
node server.js
```

Install rules under the OmegaT project directory.
In this example, two rules are used; [ja-unnatural-alphabet](https://github.com/textlint-ja/textlint-rule-ja-unnatural-alphabet) and [preset-jtf-style](https://github.com/textlint-ja/textlint-rule-preset-jtf-style).

```console
cd /path/to/omegat/project
npm install textlint-rule-ja-unnatural-alphabet textlint-rule-preset-jtf-style
```

The command above creates `node_modules` directory, under which the rule packages are installed.

Create a `.textlintrc` file in the project directory. The path must be
`/path/to/omegat/project/.textlintrc`.

```json
{
    "rules": {
        "ja-unnatural-alphabet": true,
        "preset-jtf-style": true
    }
}
```

See [Configuring textlint](https://textlint.org/docs/configuring) for details about `.textlintrc`.

Open OmegaT and load a project.

If the setup is successful, there should be `textlint` in `Check issue types`
dialog (CTRL + Shift + V).

![Screenshot of OmegaT's Select issue types dialog](assets/select_issue_types.png)

### Command Line Options

```console
Usage: node server.js [options]

Options:
  -p, --port <number>   Port number to listen on (default: 4000)
  -a, --address <address>  Network address to bind to (default: 127.0.0.1)
  -h, --help            Show this help message

```

The following command runs the server on 127.0.0.1 port 9000.

```console
node server.js -a 127.0.0.1 -p 9000
```
Update `textlint.groovy` accordingly. The following lines in the script must be updated.

```diff
--- a/textlint.groovy
+++ b/textlint.groovy
@@ -23,8 +23,8 @@ import org.omegat.util.Log
 import groovy.json.JsonOutput
 import groovy.json.JsonSlurper

-String textlintUrl = "http://127.0.0.1:4000/lint"
-String configUrl = "http://127.0.0.1:4000/config"
+String textlintUrl = "http://127.0.0.1:9000/lint"
+String configUrl = "http://127.0.0.1:9000/config"

 // The issue claass based on SimpleIssue
 class TextlintIssue extends SimpleIssue {
```

## Successful Log Messages

On successful startup, the log includes the following messages:

```console
Info: [textlint] Issue Provider registered successfully.
Info: [textlint] Dynamic project configuration listener registered.
```

```console
Info: [textlint] Project opened detected: /path/to/project
Info: [textlint] Server successfully re-configured for project.
Info: [textlint] Active Server Configuration: {"rule":[{"id":" ...
```

## License

MIT. See [LICENSE](LICENSE).

## Development

Check code style and quality using ESLint:

```console
npm run lint
```

Automatically fix code quality issues:

```console
npm run lint:fix
```

Format code using Prettier:

```console
npm run format
```

Verify formatting without modifying files:

```console
npm run format:check
```
