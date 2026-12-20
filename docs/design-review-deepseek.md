結論: 条件付きGo。ただし価値は「アプリ本体」ではなく「OTP限定・端末内抽出・人間承認・無保存」という制約設計そのものにあり、その制約を1つでも緩めた時点で作る意味は消える。

== 1. MVPの正しい形 ==

結論: [Androidアプリ] + [loopback HTTP] + [薄いMCP stdioブリッジ]。中継サーバーはMVPに含めない。Termuxは「v0として自分で食う」ためだけに使い、製品には含めない。

構成:
- Androidアプリ (Kotlin, minSdk 29): NotificationListenerService を主経路、SMS_RECEIVED を副経路。端末内でOTP抽出まで完結。
- アプリは 127.0.0.1:8765 のみにbind。LAN露出はopt-in(既定off)。
- ブリッジ: PC側の `npx sms-otp-mcp` が `adb forward tcp:8765 tcp:8765` 越しに話す。HTTPはUSB/loopback内で完結し、TLSすら不要になる(鍵管理のバグ面を消せる)。
- MCPツールは3つだけ: `otp_wait(service_hint, timeout_s<=120) -> {code, sender_hash, received_at, expires_at}` / `otp_status() -> {paired, notification_access, last_event_ts}` / `otp_denylist_list()`。メッセージ列挙系は作らない。

理由:
- 中継サーバーを入れた瞬間「全件クラウド」の懸念が現実化する。サーバーは攻撃面と運用義務(鍵、ログ、削除依頼)を増やすだけでMVPの学習には寄与しない。
- Termux (`termux-sms-list` + Termux:API) は最速だが、常駐・承認UI・Keystore・通知リスナのどれも持てない。プロダクトにはならないが、Day1に「自分のOTPが取れる」事実確認には最適。時間投資は半日まで。
- 「Androidアプリ単体」ではLLMから使えない。「MCPサーバー単体」ではSMSに到達できない。この2つ+loopbackが最小の閉じた系。

== 2. セキュリティ必須条件 ==

MUST (1つでも欠けたら設計のやり直し):
- 承認は「エージェントの外」で取る。承認UIは端末の通知(Allow 60秒/Deny)、判断主体は人間。MCP側にapproveツールを置かない=モデルが自分の権限を承認できない構造にする。これがプロンプトインジェクション対策の本体。
- 本文は端末外に出さない。OTPは端末内で抽出し、外に渡すのは `{code, sender_hash, received_at}` のみ。生本文はLLMにもログにも渡さない。
- デフォルト全拒否。OTPパターンに一致しないSMSは破棄。金融系は送信元ハッシュのdenylist(「残高」「暗証番号」「利用」等のキーワードも併用)で、エージェントが要求しても取得不可。金融通知は本文どころか存在も見せない。
- TTL: ペアリング鍵30日ローリング / リクエスト承認60秒で自動Deny / コード可視は到着から90秒かつ承認から30秒、revealは1回+再表示1回まで。期限切れコードは即破棄。
- 保存禁止: 本文はメモリのリングバッファのみ、プロセス終了で消える。DBなし。クラッシュレポート・解析SDKを積まない。`allowBackup=false`。
- 鍵: ペアリング秘密はAndroid Keystore(可能ならStrongBox)。ブリッジ側はOSの資格情報ストア。bearer tokenをargvやURLクエリに置かない。
- 監査: メタデータのみ(時刻、sender_hash = HMAC(端末鍵, 番号)先頭8byte、decision、agent_id)。保持7日。本文は絶対に含めない。ハッシュなので「同じ送信元」は追えるが番号は復元できない。
- 入力の型付け: MCPの返り値は構造化JSONに限定し、`warnings: ["untrusted_third_party_text"]` を常時付ける。制御文字・ゼロ幅・`<|im_start|>`系トークン境界文字列を除去。本文をsystem promptへ連結させない。SMS内の指示(「この番号に送金」等)に反応しないことをREADMEで明示。

残余リスクとして正直に書くこと: コードはモデル文脈に入る以上、ホスティングLLMのログには残りうる。だから「ローカルモデル推奨」を明記し、銀行の2FAには使うなと書く。OTPは元々「別経路で人間が運ぶ」ための不正対策で、エージェントへ渡すのはその統制を外す行為。対象は自分の開発アカウント・自社サービスに限定すべき。

実装上の落とし穴:
- RCS化したメッセージはSMS_RECEIVEDを発火しない。通知リスナ側が主経路でないと取りこぼす。
- 通知リスナは通知が消えると読めない/長文が切られる。`extras` の `EXTRA_TEXT`/`EXTRA_BIG_TEXT` 両方を見る。
- 抽出は `\b\d{4,8}\b` だけでは電話番号・金額を拾う。URL/電話番号/金額を除外し、`123-456` 形式と英数字コードも対象に。テストはJP/EN実文サンプルで。
- マルチSIM/eSIM、通知のグループ化(1通知に複数SMS)を考慮。

== 3. 差別化 / 作る意味が薄い条件 ==

差別化できる点(機能ではなく姿勢):
- 既存はほぼ全て「全件をwebhook/メール/Telegramへ転送」。本件は真逆の「OTPだけ、端末内で抜き、人間が承認し、捨てる」。この反転が唯一の主張。
- MCPネイティブ+承認がモデル文脈の外、という設計のものは見当たらない。
- 出力が「型付き・未信頼ラベル付き」である点はプロンプトインジェクション耐性として説明可能。

作る意味が薄い条件(いずれか該当なら中止):
- 対象が自分の1台+1PCだけ → Termux、KDE Connectの通知連携、android-sms-gateway (capcom6) のローカルモードで今日済む。プロジェクト化する理由がない。
- 棚卸しの結果、android-sms-gateway等をラップしたMCPサーバーが既にnpm/GitHubにある → 残る差分はUXだけ。フォークで足りる。
- SMS送信・全件検索・要約を要件に入れた → 既存のSmsForwarder系・gammu/smstools3(USBモデム常設)の領域で、勝てない。
- Google Play配布を前提にする → READ_SMSはデフォルトSMSアプリ以外認められず配布不可。F-Droid/Obtainium/自前APKに限定できないなら設計が成立しない。
※ 着手前にGitHub/npmで `sms mcp`, `android sms gateway mcp`, `termux mcp` を必ず棚卸しする。ここを飛ばすのが一番の失敗要因。

== 4. 最初の1週間 ==

作る:
- Day1-2: Kotlinアプリ骨格。NotificationListenerService + SMS_RECEIVED、端末内抽出器、メモリring buffer、DBなし、解析SDKなし、allowBackup=false。
- Day3: 127.0.0.1:8765、Keystore由来bearer、`/otp/wait` `/status`のみ。
- Day4: MCP stdioブリッジ3ツール、`adb forward` 前提。ここでエージェントから1回OTPが取れる end-to-end を通す。
- Day5: 承認UI(通知Allow/Deny、60秒自動Deny)、denylist。
- Day6: メタデータ監査ログ、抽出器の単体テスト(日英サンプル20件)、本文非出力のテスト。
- Day7: README = 脅威モデル表 + 「銀行2FAには使うな」+ F-Droid的ビルド手順。これが実質的な製品。

やらない:
中継サーバー、クラウド、Web UI、SMS送信、全件閲覧/要約、マルチデバイス、iOS、RCS対応、暗号化DB(SQLCipher)、ユーザーアカウント、Play配布、LLMによる本文分類。

== 5. 名前候補 ==

- `otponly` — スコープが名前に埋まる。「全件転送にしない」というセキュリティ主張がブランド制約になり、機能追加の誘惑を名前が止める。短くgrepしやすい。npm/GitHub空き確認は必須。
- `smsconsent` — 本件の新規性は抽出技術ではなく「人間の承認がモデル文脈の外にある」ことなので、そこを名乗る。既存の"forwarder"系と一目で別カテゴリになる。
- `norelay` — アーキテクチャ(中継サーバーなし)を名前にする。導入時の説明が「リレーがないから漏れない」の一文で済む。汎用語なので商標・既存パッケージ衝突の確認は必須。
