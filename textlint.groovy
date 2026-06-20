// :name = textlint client
// :description = textlint check via HTTP API with dynamic project config
//
import java.net.ConnectException
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.net.URI
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.Paths
import org.omegat.core.Core
import org.omegat.core.CoreEvents
import org.omegat.core.data.SourceTextEntry
import org.omegat.core.data.TMXEntry
import org.omegat.core.events.IProjectEventListener
import org.omegat.core.events.IProjectEventListener.PROJECT_CHANGE_TYPE
import org.omegat.gui.issues.IIssue
import org.omegat.gui.issues.IIssueProvider
import org.omegat.gui.issues.IssueProviders
import org.omegat.gui.issues.SimpleIssue
import org.omegat.util.Log
import groovy.json.JsonOutput
import groovy.json.JsonSlurper

String textlintUrl = "http://127.0.0.1:4000/lint"
String configUrl = "http://127.0.0.1:4000/config"

// The issue claass based on SimpleIssue
class TextlintIssue extends SimpleIssue {
    private final String ruleId
    private final String message
    private final int column

    TextlintIssue(SourceTextEntry ste, TMXEntry te, String ruleId, String message, int column) {
        super(ste, te)
        this.ruleId = ruleId
        this.message = message
        this.column = column
    }

    @Override
    String getTypeName() { return "textlint" }

    @Override
    String getDescription() { return "[${ruleId}] ${message} (Col ${column})" }

    @Override
    String getColor() { return "#FF8C00" }
}

final HttpClient httpClient = HttpClient.newHttpClient()
final JsonSlurper jsonSlurper = new JsonSlurper()

def textlintProvider = [
    getName: { "textlint" },
    getId: { "org.omegat.textlint.provider" },
    getIssues: { SourceTextEntry sourceEntry, TMXEntry tmxEntry ->
        List<IIssue> issues = new ArrayList<>()

        def targetText = tmxEntry.getTranslationText()
        if (!targetText || targetText.trim().isEmpty()) {
            return issues
        }

        def proj = Core.getProject()
        if (!proj) return issues

        def props = proj.getProjectProperties()
        if (props) {
            def tagPatternString = org.omegat.util.PatternConsts.getCustomTagPattern()
            if (tagPatternString) {
                try {
                    targetText = targetText.replaceAll(tagPatternString, "")
                } catch (Exception e) {
                    Log.log("[textlint] Failed to filter custom tags: " + e.getMessage())
                }
            }
            targetText = targetText.replaceAll(/<\/?[a-zA-Z]+[0-9]* ?\/?>/, "")
        }

        try {
            def jsonPayload = JsonOutput.toJson([text: targetText])
            def request = HttpRequest.newBuilder()
                    .uri(URI.create(textlintUrl))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(jsonPayload, StandardCharsets.UTF_8))
                    .build()

            def response = httpClient.send(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))

            if (response.statusCode() == 200) {
                def responseText = response.body()
                if (responseText && responseText.trim().startsWith("[")) {
                    def results = jsonSlurper.parseText(responseText)
                    if (results && results[0]?.messages?.size() > 0) {
                        results[0].messages.each { msg ->
                            issues.add(new TextlintIssue(
                                sourceEntry,
                                tmxEntry,
                                msg.ruleId as String,
                                msg.message as String,
                                msg.column as int
                            ))
                        }
                    }
                }
            } else {
                Log.log("[textlint] Server returned error status: " + response.statusCode() + " - " + response.body())
            }
        } catch (ConnectException conEx) {
            Log.logError("[textlint] ConnectException error: " + e.getMessage())
        } catch (Exception e) {
            Log.logError("[textlint] Unexpected provider error: " + e.getMessage())
        }

        return issues
    }
] as IIssueProvider

def existing = IssueProviders.getIssueProviders().find { it.getId() == "org.omegat.textlint.provider" }
if (existing) {
    IssueProviders.removeIssueProvider(existing)
}
IssueProviders.addIssueProvider(textlintProvider)
Log.log("[textlint] Issue Provider registered successfully.")

// プロジェクトイベントを監視するリスナー定義
def projectListener = [
    onProjectChanged: { PROJECT_CHANGE_TYPE eventType ->
        if (eventType == PROJECT_CHANGE_TYPE.CLOSE) {
            Log.log("[textlint] Project closed. Server configuration kept as is.")
            return
        }

        // プロジェクトが「開いた (LOAD / CREATE)」ときの処理
        if (eventType == PROJECT_CHANGE_TYPE.LOAD || eventType == PROJECT_CHANGE_TYPE.CREATE) {
            def proj = Core.getProject()
            if (!proj || !proj.getProjectProperties()) return

            String projectRoot = proj.getProjectProperties().getProjectRoot()
            Log.log("[textlint] Project opened detected: " + projectRoot)

            // .textlintrc の探索
            def rcPath = Paths.get(projectRoot, ".textlintrc")

            if (Files.exists(rcPath)) {
                try {
                    def payload = JsonOutput.toJson([
                        baseDirectory: projectRoot
                    ])

                    def request = HttpRequest.newBuilder()
                            .uri(URI.create(configUrl))
                            .header("Content-Type", "application/json")
                            .POST(HttpRequest.BodyPublishers.ofString(payload, StandardCharsets.UTF_8))
                            .build()

                    httpClient.sendAsync(request, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8))
                            .thenAccept { response ->
                                if (response.statusCode() == 200) {
                                    Log.log("[textlint] Server successfully re-configured for project.")
                                    def resBody = response.body()
                                    if (resBody && !resBody.trim().isEmpty()) {
                                        def resObj = jsonSlurper.parseText(resBody)
                                        if (resObj?.descriptor) {
                                            def inlineJson = JsonOutput.toJson(resObj.descriptor)
                                            def decodedJson = inlineJson.replaceAll(/\\u([0-9a-fA-F]{4})/) { match, group ->
                                                Integer.parseInt(group, 16) as char
                                            }
                                            Log.log("[textlint] Active Server Configuration: " + decodedJson)
                                        }
                                    }

                                } else {
                                    Log.log("[textlint] Server failed to accept config. Status: " + response.statusCode())
                                }
                            }
                            .exceptionally { ex ->
                                Log.log("[textlint] Error syncing project config: " + ex.getMessage())
                                return null
                            }
                } catch (Exception e) {
                    Log.log("[textlint] Failed to parse project .textlintrc: " + e.getMessage())
                }
            } else {
                Log.log("[textlint] No .textlintrc found in this project. Server remains in its current state.")
            }
        }
    }
] as IProjectEventListener

// イベントリスナーの登録
CoreEvents.registerProjectChangeListener(projectListener)
Log.log("[textlint] Dynamic project configuration listener registered.")
