# 작업 기준은 CLAUDE.md 하나 (모든 AI 공통 — Gemini·Antigravity도)

이 저장소를 고치는 모든 AI(Antigravity·Gemini·Codex·Claude 등)는 **고치기 전에 [CLAUDE.md](CLAUDE.md)를 끝까지 읽고 그대로 따른다.**
규칙을 여기에 따로 적지 않는다 — 두 곳에 적으면 어긋나기 때문이다. 바꿀 규칙이 있으면 CLAUDE.md만 고친다.

특히 꼭 지킬 것 (자세한 내용은 CLAUDE.md):
- 요청한 것만 고치고, 잘 되던 것은 바꾸지 않는다. 되돌리기는 좁게.
- push 전에 `bash tools/check_compile.sh`와 `python3 tests/run_tests.py`가 모두 통과해야 한다.
- 답변·커밋 메시지·코드 주석은 한국어. 한 줄에 몰아 쓴 코드 금지.
