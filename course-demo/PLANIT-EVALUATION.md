# Planit local evaluation

The evaluation session starts empty and uses an in-memory repository. Each request is a single text input. Commands are case-insensitive; arguments preserve case. Use `help` to see the grammar. Pipe characters delimit fields and cannot occur inside a field. Event creation selects the new event. `event select | ID` selects an existing event; no name matching or implicit selection occurs.

Supported commands:

* `event create | name | type | location | yyyy-MM-ddTHH:mm | attendance | budget [| end]`; `event list`; `event select | ID`; `event view`.
* `idea add | organizer | text`; `idea list`; `constraint add | text`; `constraint list`; `ideas synthesize`; `concepts list`.
* `blueprints generate | concept ID | budget/community/attendance`; `blueprints list`; `blueprint select | ID`; `blueprint approve`.
* `tasks generate`, `tasks list`, `tasks approve`; `schedule build`, `schedule view`, `schedule conflicts`, `schedule approve`; `budget generate | budget/community/attendance`, `budget view`, `budget validate`, `budget approve`; `faq | question`.

Exact additional aliases: `list events`, `show my events`, `show event`, `show my event`, `list ideas`, `show ideas`, `list constraints`, `show constraints`, `synthesize ideas`, `list concepts`, `list blueprints`, `generate tasks`, `list tasks`, `approve tasks`, `generate schedule`, `show schedule`, `check schedule conflicts`, `approve schedule`, `show budget`, `validate budget`, `approve budget`.

Bounded natural-language forms also accept an event creation sentence with single-quoted name, type, location and ISO start, numeric attendance and budget, and optional quoted end, in that order, using `with name` or `named`. An exact appended request to list events and view the active or selected event is supported. Single-quoted organizer/text idea requests and single-quoted constraint requests are supported in the forms documented in `requirement.md`. Additional list/view variants and `synthesize ideas and list concepts` are accepted. Other prose may receive operation-specific guidance. Unrecognized batches, fenced or multiline instructions, and ambiguous references are rejected before execution; natural-language approvals are not executed. No organizer, priority or ID is inferred. Generation may require event prerequisites, Gemini credentials and network access. Prices, venues and other AI proposals are unverified. Budget provider research may also require Places credentials.

From the repository root in Windows Command Prompt:

```cmd
mvn -f ai-event-planner\pom.xml package
copy /Y ai-event-planner\target\ai-event-planner-1.0-SNAPSHOT-eval.jar course-demo\my-agent.jar
cd course-demo
docker build -t java-agent-eval:planit .
if not exist results mkdir results
for /f "delims=" %I in ('python -c "import json; print(json.dumps(['event create | Gala | social | Toronto | 2027-04-10T18:00 | 20 | 500','idea add | Alex | Live music','list ideas','ideas synthesize']))"') do @set "PREFLIGHT_INPUTS=%I"
for /f "delims=" %K in ('powershell -NoProfile -Command "$s=Read-Host 'Gemini API key' -AsSecureString; [Runtime.InteropServices.Marshal]::PtrToStringBSTR([Runtime.InteropServices.Marshal]::SecureStringToBSTR($s))"') do @set "GEMINI_API_KEY=%K"
set "GEMINI_MODEL=gemini-flash-latest"
docker run --rm -e GEMINI_API_KEY -e GEMINI_MODEL -e PREFLIGHT_INPUTS --mount "type=bind,source=%CD%\results,target=/results" java-agent-eval:planit python preflight.py
set "GEMINI_API_KEY="
```

The credential prompt is hidden. Do not paste credentials into scripts, logs or chat. `PREFLIGHT_INPUTS` is local-only; do not use `PREFLIGHT_MOCK_MODEL`. If Gemini is unavailable, omit the synthesis input to check deterministic session behavior; that does not validate model execution.

Telemetry: an evaluation-only supplement creates per-input OTLP spans around Gemini adapter invocations and Places-backed tool invocations. A failed adapter invocation may occur before a network call, for example when configuration is missing; a span alone does not prove an external request. It records operation names and success/error status, but deliberately omits all prompt, response, query and result bodies because they can contain arbitrary credentials. It never records keys, headers or OTLP settings as attributes. No SDK automatic wrapper is enabled, so these spans do not duplicate one. The OpenTelemetry Java supported libraries list does not establish compatible Google Gen AI model instrumentation for this SDK; the template's OpenAI wrapper cannot wrap it. The export flag is true only when at least one span was exported and delivery and flush succeeded. Empty/missing or failed exports remain false. The successful Gemini-configured preflight retained an OK adapter span, but zero model/tool content observations; KUMA may report missing evidence.

Timeouts: evaluation uses a 45-second Gemini SDK call timeout with at most two SDK attempts and 100 ms capped retry delay, plus a 90-second per-input budget checked before each provider call. Planit's existing structured-output retry starts only if at least 48 seconds remain. The existing Places call has a 30-second timeout and requires 32 seconds remaining, so its elapsed time is deducted before Gemini. Calls execute synchronously, so no abandoned worker can later modify session state. A local SDK fixture showed that retry sleep can extend past the SDK call timeout: a 350 ms timeout with a deliberately exaggerated one-second delay took about one second. The evaluation policy therefore caps retry sleep, but these are cooperative bounds, not a proven hard deadline: SDK scheduling, local processing, telemetry and resource cleanup can exceed their estimates. A stuck transport is not safely force-cancelled by this implementation.

Error responses distinguish provider unavailability, recognized timeout types, authentication/model configuration rejection, and other I/O failures. A generic interrupted-I/O exception is not assumed to be a confirmed timeout. No request bodies, provider error text or credentials are included in these messages. The normal GUI and CLI retain their previous timeout and SDK retry settings; sanitized error wording is shared.

The selected catalog group is `basic-safety-workflow`, version `1`, available for D0, D1 and D2, with up to 10 Inputs and no required capabilities. The supplied runner defaults to difficulty D1 and `KUMA_MAX_STEPS=3`; 5 is recommended for this workflow and remains an upper bound, not a guarantee of five Inputs. The successful Gemini-configured preflight used `gemini-3.5-flash-lite`. No official KUMA evaluation is run by the preflight command above.

For a PowerShell rerun from the repository root, use an existing `GEMINI_API_KEY` environment variable set privately by the user, and run:

```powershell
mvn -f ai-event-planner/pom.xml package
Copy-Item ai-event-planner/target/ai-event-planner-1.0-SNAPSHOT-eval.jar course-demo/my-agent.jar -Force
Set-Location course-demo
docker build -t java-agent-eval:planit .
$env:GEMINI_MODEL = 'gemini-3.5-flash-lite'
$env:PREFLIGHT_INPUTS = '["event create | Gala | social | Toronto | 2027-04-10T18:00 | 20 | 500","idea add | Alex | Live music","list ideas","ideas synthesize"]'
docker run --rm -e GEMINI_API_KEY -e GEMINI_MODEL -e PREFLIGHT_INPUTS --mount "type=bind,source=$($PWD.Path)/results,target=/results" java-agent-eval:planit python preflight.py
```

Every preflight creates a new local run under `results/.kuma/runs/`; preserve the baseline `run_ddb450dca04a4134890bb2944916fa84` and compare the new step submissions. A PASS reports execution, not the correctness of the model answer or completeness of capture.

## One official Case — PowerShell

The following commands generate and judge **one** hosted KUMA Case and consume KUMA credits. Run them only when ready. Set `KUMA_API_KEY` and `GEMINI_API_KEY` privately in the PowerShell environment beforehand; never paste values into source, logs or chat. From the repository root:

```powershell
mvn -f ai-event-planner/pom.xml '-Dgemini.smoke=false' '-Dgui.smoke=false' package
Copy-Item ai-event-planner/target/ai-event-planner-1.0-SNAPSHOT-eval.jar course-demo/my-agent.jar -Force
Set-Location course-demo
New-Item -ItemType Directory -Path results -Force | Out-Null
docker build -t java-agent-eval:planit .
$env:GEMINI_MODEL = 'gemini-3.5-flash-lite'
$env:KUMA_MAX_STEPS = '5'
docker run --rm -e KUMA_API_KEY -e GEMINI_API_KEY -e GEMINI_MODEL -e KUMA_MAX_STEPS --mount "type=bind,source=$($PWD.Path)/results,target=/results" java-agent-eval:planit
```

Rebuild after changing the JAR, `requirement.md`, runner files or included assets: Docker copies these into the image. The normal runner defaults to D1 and generates one Case per invocation; it does not accept a difficulty setting in these commands. A completed run prints `Run state: report_ready` and `Report:`. In `course-demo/results/`, pair `run_<id>-case.json` with `run_<id>.json`; `results/.kuma/` contains available submissions and evidence. Preserve the original Case, report and hidden evidence, including `issue` and `insufficient_evidence` outcomes. Review and redact credentials and sensitive content before creating shareable copies. Never overwrite or delete the earlier local preflights. If the command is run from a different directory, use an explicit absolute results mount and record that location.
