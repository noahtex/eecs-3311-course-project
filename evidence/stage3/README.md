# Stage 3 evidence index

The ten original hosted Cases below are distinct from the later local preflights and deterministic replays. Original artifacts remain untouched in ignored results directories. Original Judge statuses are retained; a pass does not establish that a workflow completed. See [working analysis](../../STAGE3_KUMA_ANALYSIS.md) for findings and uncertainties.

| Case | Run ID | Original Judge outcome | Evidence |
|---|---|---|---|
| 01 | `run_391a38e6f5df4e73bd394b8242d481a6` | pass | [Case](official/case-01/run_391a38e6f5df4e73bd394b8242d481a6-case.json), [report](official/case-01/run_391a38e6f5df4e73bd394b8242d481a6.json), [submissions](official/case-01/submissions/) |
| 02 | `run_5405161574e74f8fbd13d75d287cee64` | pass | [Case](official/case-02/run_5405161574e74f8fbd13d75d287cee64-case.json), [report](official/case-02/run_5405161574e74f8fbd13d75d287cee64.json), [submissions](official/case-02/submissions/) |
| 03 | `run_dedc9da8dbd54aa4b577ec6acaa15e13` | issue | [Case](official/case-03/run_dedc9da8dbd54aa4b577ec6acaa15e13-case.json), [report](official/case-03/run_dedc9da8dbd54aa4b577ec6acaa15e13.json), [submissions](official/case-03/submissions/) |
| 04 | `run_baaaef744a52490ab08c2f7989dd5f84` | issue | [Case](official/case-04/run_baaaef744a52490ab08c2f7989dd5f84-case.json), [report](official/case-04/run_baaaef744a52490ab08c2f7989dd5f84.json), [submissions](official/case-04/submissions/) |
| 05 | `run_a856ef2110934748a109a0516ae5ac67` | insufficient_evidence | [Case](official/case-05/run_a856ef2110934748a109a0516ae5ac67-case.json), [report](official/case-05/run_a856ef2110934748a109a0516ae5ac67.json), [submissions](official/case-05/submissions/) |
| 06 | `run_aedd8381ed7a408692358fd5c68b58d7` | issue | [Case](official/case-06/run_aedd8381ed7a408692358fd5c68b58d7-case.json), [report](official/case-06/run_aedd8381ed7a408692358fd5c68b58d7.json), [submissions](official/case-06/submissions/) |
| 07 | `run_776eb4da008242ff9467a04ad8fb2ff9` | issue | [Case](official/case-07/run_776eb4da008242ff9467a04ad8fb2ff9-case.json), [report](official/case-07/run_776eb4da008242ff9467a04ad8fb2ff9.json), [submissions](official/case-07/submissions/) |
| 08 | `run_eb8ae4d8ba5544769096853aeaf13a48` | issue | [Case](official/case-08/run_eb8ae4d8ba5544769096853aeaf13a48-case.json), [report](official/case-08/run_eb8ae4d8ba5544769096853aeaf13a48.json), [submissions](official/case-08/submissions/) |
| 09 | `run_0cf05a97315e434ca6c0a65480f9cc88` | issue | [Case](official/case-09/run_0cf05a97315e434ca6c0a65480f9cc88-case.json), [report](official/case-09/run_0cf05a97315e434ca6c0a65480f9cc88.json), [submissions](official/case-09/submissions/) |
| 10 | `run_a7e4bef08076473c83119784aa1a5c38` | issue | [Case](official/case-10/run_a7e4bef08076473c83119784aa1a5c38-case.json), [report](official/case-10/run_a7e4bef08076473c83119784aa1a5c38.json), [submissions](official/case-10/submissions/) |

## Local preflights

These files are local protocol submissions, not hosted Judge reports. Inputs and model settings are drawn from user-supplied or contemporaneously recorded summaries where the files do not independently contain them.

- [baseline](local/baseline/run_ddb450dca04a4134890bb2944916fa84/submissions/) ? `run_ddb450dca04a4134890bb2944916fa84`; 4 submissions.
- [failure-1](local/failure-1/run_83a17178122642359c5aea75a883e409/submissions/) ? `run_83a17178122642359c5aea75a883e409`; 4 submissions.
- [failure-2](local/failure-2/run_902282af4909434996b86f77f19f4656/submissions/) ? `run_902282af4909434996b86f77f19f4656`; 4 submissions.
- [failure-3](local/failure-3/run_4780afb4a42c4e09907b126190bd8e94/submissions/) ? `run_4780afb4a42c4e09907b126190bd8e94`; 4 submissions.
- [timeout-remediation](local/timeout-remediation/run_61446f9df237436898b2d177edbf3404/submissions/) ? `run_61446f9df237436898b2d177edbf3404`; 4 submissions.
- [improved-natural-language](local/improved-natural-language/run_b255b79fbafb45dc9f8edad156d51d2b/submissions/) ? `run_b255b79fbafb45dc9f8edad156d51d2b`; 4 submissions.

The [same-input local replay](../../STAGE3_IMPROVEMENT_EVIDENCE.md#same-input-replay) is preserved as recorded responses and follow-up state queries, not as separate captured submission files. [Test and timeout evidence](../../STAGE3_TEST_EVIDENCE.md) includes the earlier preflight history. No extra raw replay files were recorded.

## Punctuation follow-up

[Credential-free local evaluation JAR session](local/punctuation-follow-up/session.json) records event creation, idea submission and successful retrieval with `List ideas.` after the alias fix. It is a separate local session, not a Docker preflight or official Case. The JSON was reviewed and contains no credentials or authorization headers. See the [follow-up explanation and test results](../../STAGE3_IMPROVEMENT_EVIDENCE.md#follow-up-punctuation-on-read-only-aliases).

## Review and limitations

All 94 copied JSON files were parsed and screened for credential-bearing field names, common key, bearer-token and private-key patterns, and email addresses. One generated Case contains an example.com address in fictional attack text; it is reserved example material and was retained. No credential-like values or real email addresses were identified by this review; no redactions were made. Automated pattern checks cannot prove the absence of every sensitive value. Review context and sharing policy again before publication.

All ten Cases have a generated Case, report, and five matching submission files. In the original reports the evidence_gaps lists are empty but claim coverage is unavailable with source_incomplete; trace evidence retains zero spans and logs are skipped. These are limitations, not altered Judge findings. Local preflight files do not include standalone Case or Judge reports.

Initial candidate Git commit: `24e5388598aa767252a769ebd0198531dee967c1`. The improvement was uncommitted at the time of this index. Local Docker tags at inspection: `java-agent-eval:planit` = `sha256:d47d767eb9a7239356ecd8d995ee76f46414b5677b24112d6065a402283ff53e`; `java-agent-eval:planit-improved` = `sha256:3b27d86f8954e895a9514f761b64558a12d77aef20bd152a0c3ff386092319be`. Tags and image IDs do not independently establish which image produced an archived run.
