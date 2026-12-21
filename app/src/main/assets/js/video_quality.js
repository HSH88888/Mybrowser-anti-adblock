// ⛶ 제어창 화질 알약 — 지금 해상도 읽기(window.__mybQuality)·바꾸기(window.__mybQualitySet) (1.0.124)
// 보고 형식: "유튜브여부|지금 화질|id:이름,id:이름"  (자바 VideoQuality.Pure가 읽는다 — 줄바꿈·따옴표 없이)
//   예) "1|1080p60|hd1080:1080p,hd720:720p,large:480p"   "0|720p|" (일반 사이트 영상)
// 1.0.125 (사용자 제보): 중복 실행 방지 변수가 yt_quality.js의 window.__mybQi와 겹쳐,
//   유튜브에서는 유튜브 화질 자동 적용이 먼저 __mybQi=1을 세워 두는 바람에 이 파일이 통째로
//   건너뛰어져 __mybQuality가 정의되지 않았다(알약이 '화질'에서 안 바뀜). 그래서 __mybVqi로 옮겼다 —
//   assets/js에서 중복 실행 방지 변수는 파일마다 하나씩, 이름이 겹치면 안 된다(static_checks가 검사).
(function () {
  if (window.__mybVqi) return;
  window.__mybVqi = 1;

  // 유튜브 플레이어 API의 화질 레벨 → 화면에 쓰는 이름 (자바 VideoQuality.Pure.LEVELS와 같다)
  var NAMES = {
    highres: '4320p',
    hd2160: '2160p',
    hd1440: '1440p',
    hd1080: '1080p',
    hd720: '720p',
    large: '480p',
    medium: '360p',
    small: '240p',
    tiny: '144p',
  };

  // 유튜브 플레이어 (일반 재생 #movie_player · 쇼츠 #shorts-player · 그 밖의 .html5-video-player)
  function player() {
    var ps = document.querySelectorAll('#movie_player,#shorts-player,.html5-video-player');
    for (var i = 0; i < ps.length; i++) {
      var p = ps[i];
      if (p && typeof p.getPlaybackQuality === 'function') return p;
    }
    return null;
  }

  // 유튜브가 아닌 사이트: 화면에 보이는(또는 재생 중인) 가장 큰 영상의 videoHeight
  function bigVideo() {
    var vs = document.querySelectorAll('video'),
      best = null,
      score = -1;
    for (var i = 0; i < vs.length; i++) {
      var v = vs[i];
      if (!v || !v.videoHeight) continue;
      var r = v.getBoundingClientRect(),
        s = Math.max(0, r.width) * Math.max(0, r.height);
      if (v.paused) s *= 0.5; // 멈춘 영상보다 재생 중인 영상을 먼저
      if (s > score) {
        score = s;
        best = v;
      }
    }
    return best;
  }

  function report() {
    var p = player();
    if (p) {
      var cur = '';
      try {
        cur = (p.getPlaybackQualityLabel && p.getPlaybackQualityLabel()) || '';
      } catch (e) {}
      if (!cur) {
        try {
          cur = NAMES[(p.getPlaybackQuality && p.getPlaybackQuality()) || ''] || '';
        } catch (e) {}
      }
      var out = [],
        seen = {};
      try {
        var lv = (p.getAvailableQualityLevels && p.getAvailableQualityLevels()) || [];
        for (var i = 0; i < lv.length; i++) {
          var id = lv[i],
            nm = NAMES[id];
          if (!nm || seen[id]) continue;
          seen[id] = 1;
          out.push(id + ':' + nm);
        }
      } catch (e) {}
      if (!cur) {
        var pv = bigVideo();
        if (pv) cur = pv.videoHeight + 'p';
      }
      return '1|' + cur + '|' + out.join(',');
    }
    var v = bigVideo();
    return '0|' + (v ? v.videoHeight + 'p' : '') + '|';
  }

  // 고르기: 'auto' = 자동, 그 밖에는 유튜브 레벨 id(hd1080 등). 바꿨으면 true
  function set(id) {
    var p = player();
    if (!p) return false;
    var q = !id || id === 'auto' || id === 'default' ? 'default' : id;
    // 앱의 '유튜브 화질' 자동 적용(yt_quality.js)이 3초마다 다시 걸어 방금 고른 화질을 되돌리므로
    // 이 페이지만 그 반복을 끈다 (앱 설정 값은 그대로 둔다)
    window.__mybQ = 0;
    var ok = false;
    try {
      if (p.setPlaybackQualityRange) {
        p.setPlaybackQualityRange(q, q);
        ok = true;
      }
      if (p.setPlaybackQuality) {
        p.setPlaybackQuality(q);
        ok = true;
      }
    } catch (e) {}
    return ok;
  }

  window.__mybQuality = report;
  window.__mybQualitySet = set;
})();
