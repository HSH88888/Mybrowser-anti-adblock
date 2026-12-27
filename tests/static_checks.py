"""정적 검사 진입점 (도메인별 tests/checks/*.py 모듈 실행기)."""
import sys
from pathlib import Path

HERE = Path(__file__).resolve().parent
if str(HERE) not in sys.path:
    sys.path.insert(0, str(HERE))

from checks import core  # noqa: E402
from checks import home_shortcuts  # noqa: E402
from checks import video_media  # noqa: E402
from checks import ui_theme  # noqa: E402
from checks import ai_voice_security  # noqa: E402
from checks import vocab  # noqa: E402
from checks._common import method_body, js_guard_names  # noqa: F401, E402


def run_all():
    core.check_js_files()
    core.check_feature_wiring()
    core.check_docs()
    home_shortcuts.check_home()
    home_shortcuts.check_shortcut_drag()
    ui_theme.check_address_bar()
    ui_theme.check_theme()
    ui_theme.check_bottom_bar_and_more()
    video_media.check_yt_ad_reload()
    ui_theme.check_ui_cards_1090()
    home_shortcuts.check_home_long_press_1093()
    ai_voice_security.check_sns_app_jump_1090()
    video_media.check_av_sync_1091()
    ai_voice_security.check_geo_permission_1094()
    video_media.check_fullscreen_bar_and_swipe_1096()
    core.check_cleanup_1097()
    ui_theme.check_menu_1101()
    video_media.check_fullscreen_1099()
    video_media.check_fullscreen_direction_1100()
    ai_voice_security.check_image_search_1103()
    ai_voice_security.check_image_search_1104()
    video_media.check_yt_unmute_1105()
    ui_theme.check_web_dark_1106()
    ai_voice_security.check_ai_panel_1107()
    ai_voice_security.check_ai_langs_1109()
    ui_theme.check_theme_link_1110()
    ui_theme.check_theme_link_1114()
    video_media.check_fullscreen_autohide_1112()
    home_shortcuts.check_home_dials_restore_1113()
    video_media.check_video_auto_aspect_1116()
    video_media.check_video_controls_1117()
    ui_theme.check_app_icon_1118()
    ui_theme.check_app_icon_1119()
    ui_theme.check_webp_and_r8_1120()
    ui_theme.check_vector_icons_1121()
    video_media.check_fullscreen_122()
    video_media.check_video_quality_124()
    core.check_js_guards_125()
    ui_theme.check_exit_button_126()
    core.check_self_check_127()
    video_media.check_aspect_entry_128()
    ui_theme.check_systembars_129()
    ai_voice_security.check_mic_129()
    home_shortcuts.check_dials_save_129()
    home_shortcuts.check_address_drop_282()
    home_shortcuts.check_address_drop_283()
    core.check_130()
    video_media.check_normal_bar_hide_22()
    ui_theme.check_bottom_bar_224()
    video_media.check_bar_224()
    video_media.check_bar_225()
    core.check_stability_4()
    core.check_225()
    video_media.check_bar_226()
    video_media.check_ext_ytlr_226()
    video_media.check_ext_ytlr_228()
    video_media.check_ext_ytlr_229()
    video_media.check_ext_ytlr_238()
    video_media.check_ext_ytlr_239()
    video_media.check_fs_bg_254()
    video_media.check_fs_lock_259()
    video_media.check_fs_lock_260()
    video_media.check_fs_reveal_264()
    video_media.check_fs_exit_row_266()
    video_media.check_fx_save_button_270()
    video_media.check_load_meter_274()
    video_media.check_sound_fx_275()
    video_media.check_pos_block_sync_278()
    core.check_adblock_thread_101()
    core.check_ad_debug_export_102()
    core.check_yt_adblock_103()
    core.check_yt_adblock_104()
    core.check_yt_adblock_105()
    core.check_yt_adblock_106()
    core.check_yt_adblock_107()
    core.check_yt_adblock_108()
    core.check_yt_adblock_109()
    core.check_yt_adblock_110()
    core.check_237()
    vocab.check_fs_240()
    vocab.check_vocab_240()
    vocab.check_fs_reflow_246()
    core.check_syntax()
    ui_theme.check_update_285()


if __name__ == "__main__":
    run_all()
    # 따로 돌려도 FAIL이 있으면 종료 코드 1 (예전엔 늘 0이라 실패를 놓칠 수 있었다 — 2.0.48)
    import common  # noqa: E402
    sys.exit(1 if any(not r[1] for r in common.results) else 0)
