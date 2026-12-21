// 유튜브 화질 자동 선택 (window.__mybQ: 9 최고, 7 1440p, 6 1080p, 5 720p, 0 끄기). 직접 바꾼 화질은 그대로 둠
(function () {
  if (window.__mybQi || location.hostname.indexOf('youtube.com') < 0) return;
  window.__mybQi = 1;
  var R = { tiny: 1, small: 2, medium: 3, large: 4, hd720: 5, hd1080: 6, hd1440: 7, hd2160: 8, highres: 9 },
    done = {};
  function fix() {
    var c = window.__mybQ | 0;
    if (!c || location.hostname.indexOf('youtube.com') < 0) return;
    document.querySelectorAll('#movie_player,#shorts-player,.html5-video-player').forEach(function (p) {
      try {
        if (typeof p.getAvailableQualityLevels !== 'function') return;
        var lv = p.getAvailableQualityLevels() || [],
          best = null;
        for (var i = 0; i < lv.length; i++) {
          var r = R[lv[i]];
          if (r && r <= c && (!best || r > R[best])) best = lv[i];
        }
        if (!best) return;
        var id = '';
        try {
          id = (p.getVideoData && p.getVideoData().video_id) || '';
        } catch (e) {}
        var k = id + '|' + best,
          n = done[k] || 0,
          cur = p.getPlaybackQuality ? p.getPlaybackQuality() : '';
        if (cur === best) {
          done[k] = 99;
          return;
        }
        if (n >= 5) return;
        done[k] = n + 1;
        if (p.setPlaybackQualityRange) p.setPlaybackQualityRange(best, best);
        if (p.setPlaybackQuality) p.setPlaybackQuality(best);
      } catch (e) {}
    });
  }
  window.__mybQfix = fix;
  try {
    var q = { 5: 720, 6: 1080, 7: 1440, 8: 2160, 9: 4320 }[window.__mybQ | 0];
    if (q) {
      var t = Date.now();
      localStorage.setItem(
        'yt-player-quality',
        JSON.stringify({
          data: JSON.stringify({ quality: q, previousQuality: q }),
          expiration: t + 2592e6,
          creation: t,
        }),
      );
    }
  } catch (e) {}
  ['loadedmetadata', 'playing'].forEach(function (t) {
    document.addEventListener(
      t,
      function () {
        setTimeout(fix, 300);
        setTimeout(fix, 1500);
      },
      true,
    );
  });
  setInterval(fix, 3000);
})();
