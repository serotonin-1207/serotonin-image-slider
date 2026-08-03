package com.serotonin.imageslider.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.serotonin.imageslider.BuildConfig

/** 매뉴얼 한 문단. [title]이 비어 있으면 본문만 표시한다. */
private data class ManualBlock(val title: String, val body: String)

private data class ManualChapter(val tab: String, val summary: String, val blocks: List<ManualBlock>)

@Composable
fun ManualScreen(onBack: () -> Unit) {
    var selected by remember { mutableIntStateOf(0) }
    val chapters = remember { manualChapters() }
    AppPage("사용 설명서", onBack) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).background(
                Brush.linearGradient(
                    listOf(
                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.30f),
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.22f),
                    ),
                ),
            ),
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = selected,
                containerColor = Color.Transparent,
                edgePadding = 16.dp,
            ) {
                chapters.forEachIndexed { index, chapter ->
                    Tab(
                        selected = index == selected,
                        onClick = { selected = index },
                        text = { Text(chapter.tab, style = MaterialTheme.typography.titleMedium) },
                    )
                }
            }
            val chapter = chapters[selected]
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(chapter.tab, style = MaterialTheme.typography.headlineSmall)
                    HelpBadge(chapter.tab, chapter.summary)
                }
                Text(
                    chapter.summary,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                chapter.blocks.forEach { block ->
                    Column(
                        Modifier.fillMaxWidth().clip(MaterialTheme.shapes.extraLarge)
                            .background(MaterialTheme.colorScheme.surface.copy(alpha = 0.62f))
                            .border(1.dp, Color.White.copy(alpha = 0.74f), MaterialTheme.shapes.extraLarge)
                            .padding(18.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        if (block.title.isNotBlank()) {
                            Text(block.title, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                            HorizontalDivider()
                        }
                        Text(block.body, style = MaterialTheme.typography.bodyLarge)
                    }
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    "serotonin Image Slider ${BuildConfig.VERSION_NAME} · 문의 serotonin.1207@gmail.com",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

// ---------------------------------------------------------------------------
// 각 설정 항목 옆 물음표에 쓰는 짧은 설명. 매뉴얼 본문과 문구를 맞춰 둔다.
// ---------------------------------------------------------------------------

object HelpText {
    const val PLAYBACK_MODE =
        "이 액자가 지금 어떤 방식으로 운영되고 있는지 보여 줍니다.\n\n" +
            "• 자동 운영 - 설정하신 시간표대로 켜지고 꺼집니다. 평소에는 이 상태로 두십시오\n" +
            "• 수동 재생 - 시간표를 무시하고 계속 재생합니다\n" +
            "• 수동 정지 - 시간표를 무시하고 정지해 있습니다\n\n" +
            "수동 재생과 수동 정지는 직접 해제하실 때까지 유지됩니다. " +
            "정해진 시간에 자동으로 켜지지 않는다면 이 항목부터 확인해 주십시오."

    const val PHOTO =
        "사진과 영상을 어떤 순서로 얼마나 오래 보여줄지 정합니다. " +
            "한 장을 몇 초간 보여줄지, 다음 장으로 넘어갈 때 어떤 효과를 쓸지, " +
            "지난번에 보던 자리에서 이어볼지 처음부터 볼지를 선택합니다. " +
            "영상을 재생할 때 영상 소리를 낼지 배경음악을 유지할지도 여기서 정합니다."

    const val QUALITY =
        "사진이 화면에 어떻게 맞춰질지 정합니다.\n\n" +
            "• 여백 흐리게 - 사진 전체를 보여주고 남는 여백을 흐린 배경으로 채웁니다\n" +
            "• 여백 검게 - 사진 전체를 보여주고 여백을 검게 둡니다\n" +
            "• 화면 채우기 - 화면을 가득 채우되 사진의 가장자리가 잘릴 수 있습니다"

    const val MEMORY =
        "사진을 보면서 추억을 함께 떠올릴 수 있게 화면에 정보를 얹습니다. " +
            "촬영 날짜와 시간, 촬영 장소, 달력, 날씨를 켜고 끌 수 있고 글자 크기도 조절합니다.\n\n" +
            "촬영 장소는 사진 자체에 위치 정보가 들어 있을 때만 나옵니다. " +
            "지금 태블릿이 있는 곳을 사진 위치인 것처럼 보여주지 않습니다."

    const val TRANSITION =
        "사진이 다음 장으로 넘어갈 때의 움직임을 고릅니다. " +
            "고르면 바로 위에서 미리보기가 자동으로 반복되니 눈으로 확인하고 정하시면 됩니다.\n\n" +
            "전환 효과 시간은 넘어가는 데 걸리는 시간입니다. 길게 하면 더 부드럽고, 짧게 하면 경쾌합니다.\n\n" +
            "켄 번즈 움직임은 사진이 머무는 동안 아주 천천히 확대·이동시켜 정지 화면처럼 보이지 않게 합니다."

    const val SCHEDULE =
        "사진과 음악을 각각 몇 시부터 몇 시까지 동작시킬지 정합니다. " +
            "숫자를 위아래로 굴려서 시각을 맞추시면 됩니다.\n\n" +
            "요일별로 잠시 쉬는 시간을 따로 둘 수도 있습니다. " +
            "밤 10시부터 새벽 2시처럼 자정을 넘어가는 시간도 설정할 수 있습니다.\n\n" +
            "여기서 정한 시간표는 운영 방식이 ‘자동 운영’일 때만 적용됩니다."

    const val SYSTEM =
        "앱이 제때 켜지고 꺼지도록 태블릿에 필요한 권한을 확인하고, " +
            "사진과 음악의 운영 시간과 요일별 휴식 시간을 정합니다.\n\n" +
            "권한 항목에 빨간 표시가 있으면 눌러서 허용해 주세요. " +
            "허용하지 않으면 예약 시간에 자동으로 시작되지 않을 수 있습니다."

    const val MUSIC =
        "배경음악의 재생 순서, 반복 방식, 소리 크기, 부드럽게 커지고 작아지는 정도를 정합니다. " +
            "여기서 정한 음량은 이 앱 안에서만 적용되며 태블릿 전체 음량과는 별개입니다."

    const val DIAGNOSTICS =
        "앱이 제대로 동작하는지 확인하고 문제가 생겼을 때 기록을 남기는 곳입니다. " +
            "저장 공간, 재생하지 못한 영상, 부팅 기록을 볼 수 있고, " +
            "오류 기록을 지정한 이메일로 보낼 수 있습니다. " +
            "오류 보고에 사진·영상·음악 원본은 절대 포함되지 않습니다."

    const val BACKUP =
        "지금까지 맞춰 놓은 설정을 파일 하나로 저장하고 나중에 되돌립니다. " +
            "태블릿을 초기화하거나 앱을 다시 설치하기 전에 저장해 두면 " +
            "설정을 처음부터 다시 잡지 않아도 됩니다. " +
            "사진·영상·음악 파일 자체는 여기에 포함되지 않습니다."

    const val PHOTO_STATUS =
        "사진·영상 기능이 지금 켜져 있는지, 몇 시부터 몇 시까지 동작하는지, " +
            "등록된 폴더와 파일이 몇 개인지 보여줍니다."

    const val MUSIC_STATUS =
        "음악 기능이 지금 켜져 있는지, 몇 시부터 몇 시까지 동작하는지, " +
            "등록된 폴더와 파일이 몇 개인지 보여줍니다."

    const val FAMILY =
        "가족의 이름과 생년월일을 적어 두면, 사진을 볼 때 그 사진을 찍은 날 각자 몇 살이었는지 함께 보여 줍니다. " +
            "나이는 한국식 세는 나이입니다.\n\n" +
            "사진에 촬영 날짜 정보가 있어야 계산할 수 있습니다. " +
            "아직 태어나기 전인 사람은 표시하지 않습니다.\n\n" +
            "생년월일은 태블릿 안에만 저장되고 밖으로 나가지 않습니다."

    const val UPLOAD =
        "휴대폰이나 노트북에서 태블릿으로 사진·영상·음악을 무선으로 옮깁니다. " +
            "서버 시작을 누르면 QR 코드와 접속 코드가 나오고, " +
            "같은 Wi-Fi에 연결된 휴대폰으로 QR을 찍으면 업로드 화면이 열립니다.\n\n" +
            "같은 화면에서 슬라이드쇼를 켜고 끄거나 설정을 바꾸는 원격 조작도 됩니다. " +
            "인터넷이 아니라 집 안 Wi-Fi 안에서만 동작하며 외부로 전송되지 않습니다."
}

// ---------------------------------------------------------------------------

private fun manualChapters(): List<ManualChapter> = listOf(
    ManualChapter(
        tab = "처음 시작",
        summary = "앱을 처음 켰을 때 순서대로 해야 할 일을 정리했습니다.",
        blocks = listOf(
            ManualBlock(
                "이 앱은 무엇인가요",
                "태블릿을 사진 액자로 바꿔 주는 앱입니다. " +
                    "가지고 있는 사진과 영상을 정해진 시간에 자동으로 넘겨 가며 보여 주고, " +
                    "배경음악을 함께 틀어 줍니다.\n\n" +
                    "한 번 설정해 두면 매일 정해진 시간에 알아서 켜지고 꺼집니다. " +
                    "태블릿을 껐다 켜도 설정은 그대로 남습니다.",
            ),
            ManualBlock(
                "1단계 · 사진 폴더 등록",
                "홈 화면에서 사진·영상 폴더를 누르고 폴더 추가를 선택합니다. " +
                    "태블릿 안의 어느 폴더든 고를 수 있고 여러 개를 등록해도 됩니다.\n\n" +
                    "하위 폴더 포함을 켜 두면 그 안에 들어 있는 폴더의 사진까지 모두 찾아 줍니다. " +
                    "보통 DCIM 폴더를 등록하면 태블릿으로 찍은 사진이 모두 들어옵니다.",
            ),
            ManualBlock(
                "2단계 · 음악 폴더 등록",
                "배경음악을 틀고 싶다면 음악 폴더도 같은 방법으로 등록합니다. " +
                    "음악 없이 사진만 보여 줘도 됩니다.",
            ),
            ManualBlock(
                "3단계 · 권한 허용",
                "설정 화면의 시스템 설정 항목을 열고 빨간 표시가 있는 권한을 모두 허용해 주세요.\n\n" +
                    "특히 다음 세 가지는 꼭 필요합니다.\n" +
                    "• 정확한 알람 - 정해진 시간에 자동으로 켜지게 합니다\n" +
                    "• 배터리 최적화 제외 - 오래 켜 두어도 앱이 꺼지지 않게 합니다\n" +
                    "• 다른 앱 위에 표시 - 잠금 화면 위로 슬라이드쇼를 띄웁니다",
            ),
            ManualBlock(
                "4단계 · 시간 정하기",
                "설정의 시스템 설정에서 사진과 음악이 각각 몇 시부터 몇 시까지 동작할지 정합니다. " +
                    "예를 들어 오전 7시부터 밤 10시까지로 해 두면 그 시간에만 재생됩니다.\n\n" +
                    "요일별로 쉬는 시간을 따로 둘 수도 있습니다. " +
                    "예를 들어 월요일 오전에는 잠시 꺼 두는 식입니다.",
            ),
            ManualBlock(
                "5단계 · 시작",
                "홈 화면 아래쪽의 전체 슬라이드쇼 시작을 누르면 바로 재생됩니다. " +
                    "이후로는 정해진 시간에 자동으로 시작되므로 따로 누르지 않아도 됩니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "사진·영상",
        summary = "사진과 영상을 어떻게 보여줄지에 관한 모든 설정입니다.",
        blocks = listOf(
            ManualBlock(
                "보여주는 순서",
                "순차는 폴더에 담긴 순서대로, 무작위는 매번 섞어서 보여 줍니다. " +
                    "사진이 많다면 무작위가 매번 새로운 느낌을 줍니다.",
            ),
            ManualBlock(
                "이어보기와 처음부터",
                "이어보기는 지난번에 보던 자리부터 계속합니다. " +
                    "처음부터는 재생할 때마다 첫 장으로 돌아갑니다.",
            ),
            ManualBlock(
                "표시 시간과 전환 시간",
                "표시 시간은 사진 한 장을 몇 초 동안 보여줄지입니다. " +
                    "전환 시간은 다음 사진으로 넘어가는 데 걸리는 시간입니다.\n\n" +
                    "천천히 감상하려면 표시 시간을 길게, " +
                    "여러 장을 빠르게 훑어보려면 짧게 맞춥니다.",
            ),
            ManualBlock(
                "전환 효과",
                "사진이 바뀔 때의 움직임입니다. 부드럽게 겹쳐지거나, 옆으로 밀리거나, " +
                    "천천히 확대되는 등 여러 가지가 있습니다. " +
                    "축제 무작위를 고르면 매번 다른 효과가 나옵니다.\n\n" +
                    "설정 화면에서 고르면 바로 미리보기로 확인할 수 있습니다.",
            ),
            ManualBlock(
                "화면에 맞추는 방식",
                "여백 흐리게는 사진 전체를 보여 주고 남는 곳을 같은 사진의 흐린 배경으로 채웁니다. " +
                    "가장 자연스러워서 기본으로 권합니다.\n\n" +
                    "여백 검게는 남는 곳을 검게 둡니다.\n\n" +
                    "화면 채우기는 화면을 가득 채우지만 사진의 위아래나 좌우가 잘릴 수 있습니다.",
            ),
            ManualBlock(
                "영상 재생",
                "영상도 사진과 같은 목록에서 순서대로 재생됩니다. " +
                    "영상이 나올 때 어떻게 할지 두 가지 중에 고릅니다.\n\n" +
                    "• 영상 소리 재생 - 영상의 소리를 들려주고 배경음악은 잠시 멈춥니다\n" +
                    "• 영상 무음 - 영상은 소리 없이 나오고 배경음악이 계속됩니다\n\n" +
                    "재생할 수 없는 영상은 건너뛰고 다음 항목으로 넘어갑니다.",
            ),
            ManualBlock(
                "영상 소리 바로 듣기",
                "영상이 나오는 동안 화면 위쪽에 영상 소리 듣기 버튼이 보입니다. " +
                    "누르면 그 영상만 바로 소리가 나오고 배경음악은 잠시 멈춥니다.\n\n" +
                    "다음 사진으로 넘어가면 배경음악이 저절로 다시 나옵니다. " +
                    "설정을 바꾸는 것이 아니라 지금 보는 영상에만 적용되므로 마음 편히 누르셔도 됩니다.",
            ),
            ManualBlock(
                "영상 앞뒤로 옮기기",
                "영상이 나올 때 화면 아래에 반투명한 진행 막대가 보입니다. " +
                    "얼마나 지났는지, 전체 길이가 얼마인지 알 수 있습니다.\n\n" +
                    "막대의 동그란 점을 손가락으로 끌면 원하는 부분으로 바로 옮겨 볼 수 있습니다.",
            ),
            ManualBlock(
                "사진 크게 보기",
                "일시정지 버튼을 누른 뒤에는 손가락 두 개를 벌려 사진을 크게 볼 수 있습니다. " +
                    "확대한 상태에서 손가락으로 끌면 보고 싶은 곳으로 옮겨집니다.\n\n" +
                    "최대 여섯 배까지 커집니다. 다시 재생을 누르거나 다음 사진으로 넘어가면 원래 크기로 돌아옵니다.",
            ),
            ManualBlock(
                "즐겨찾기와 숨기기",
                "슬라이드쇼를 보다가 마음에 드는 사진은 즐겨찾기로 표시할 수 있습니다. " +
                    "즐겨찾기만 보기를 켜면 표시해 둔 사진만 나옵니다.\n\n" +
                    "보고 싶지 않은 사진은 숨기기로 목록에서 뺄 수 있습니다. " +
                    "숨긴 사진은 지워지는 것이 아니라 다시 되돌릴 수 있습니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "음악",
        summary = "배경음악 재생에 관한 설정입니다.",
        blocks = listOf(
            ManualBlock(
                "재생 순서와 반복",
                "순차는 폴더 순서대로, 무작위는 섞어서 재생합니다. " +
                    "반복 방식으로 전체 반복이나 한 곡 반복을 고를 수 있습니다.",
            ),
            ManualBlock(
                "음량",
                "이 앱 안에서만 적용되는 음량입니다. " +
                    "태블릿 전체 음량을 그대로 두고 배경음악만 조금 작게 하고 싶을 때 씁니다.",
            ),
            ManualBlock(
                "페이드 인·아웃",
                "음악이 시작될 때 소리가 서서히 커지고, 끝날 때 서서히 작아지게 합니다. " +
                    "갑자기 소리가 나거나 뚝 끊기는 느낌이 없어 편안합니다.",
            ),
            ManualBlock(
                "미니 라디오",
                "슬라이드쇼를 보는 중에 화면 한쪽에 작고 반투명한 조작판이 나옵니다. " +
                    "지금 나오는 곡 이름을 보고, 이전 곡과 다음 곡으로 넘기고, " +
                    "음량을 조절할 수 있습니다.",
            ),
            ManualBlock(
                "음악이 멈추는 때",
                "슬라이드쇼에서 나가거나 모든 기능을 종료하면 음악도 함께 멈춥니다. " +
                    "영상 소리 재생을 선택한 경우 영상이 나오는 동안에도 잠시 멈춥니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "추억 정보",
        summary = "사진 위에 날짜, 장소, 달력, 날씨를 함께 보여 주는 기능입니다.",
        blocks = listOf(
            ManualBlock(
                "촬영 날짜와 시간",
                "사진을 찍은 날짜와 시간을 화면에 표시합니다. " +
                    "언제 찍은 사진인지 바로 알 수 있어 추억을 떠올리기 좋습니다. " +
                    "글자 크기는 따로 조절할 수 있습니다.",
            ),
            ManualBlock(
                "촬영 장소",
                "사진에 위치 정보가 들어 있으면 어디서 찍었는지 표시합니다.\n\n" +
                    "위치 정보가 없는 사진에는 아무것도 표시하지 않습니다. " +
                    "지금 태블릿이 있는 곳을 사진의 촬영 장소인 것처럼 보여 주는 일은 없습니다.",
            ),
            ManualBlock(
                "달력",
                "화면 위에 투명한 달력을 띄웁니다. 일요일부터 시작하고 한국 공휴일이 표시됩니다.\n\n" +
                    "손가락으로 끌어서 원하는 자리로 옮길 수 있고 크기도 조절됩니다.\n\n" +
                    "달력 위쪽의 좌우 화살표를 누르면 지난달과 다음달을 볼 수 있습니다. " +
                    "다른 달을 보고 있으면 이번 달로 버튼이 나오고, " +
                    "그냥 두어도 1분 뒤에는 저절로 이번 달로 돌아옵니다.",
            ),
            ManualBlock(
                "날씨",
                "왼쪽에는 오늘의 시간대별 날씨가, 오른쪽에는 일주일 날씨가 나옵니다.\n\n" +
                    "글씨가 작아 보이면 설정에서 날씨 크기를 최대 300%까지 키울 수 있습니다. " +
                    "크게 하면 달력 카드의 폭도 함께 넓어져서 글자가 눌리지 않습니다.\n\n" +
                    "위치를 자동으로 찾지 못하면 설정에서 도시 이름을 직접 입력하면 됩니다.",
            ),
            ManualBlock(
                "가족 나이",
                "가족의 이름과 생년월일을 적어 두면, 그 사진을 찍은 날 각자 몇 살이었는지 함께 보여 줍니다. " +
                    "나이는 한국식 세는 나이입니다.\n\n" +
                    "설정의 가족 나이 표시에서 가족 추가를 눌러 이름과 생년월일 8자리를 적으면 됩니다. " +
                    "예를 들어 1945년 3월 20일생이면 19450320 이라고 씁니다.\n\n" +
                    "사진에 촬영 날짜가 있어야 계산할 수 있고, 아직 태어나기 전인 사람은 나오지 않습니다. " +
                    "생년월일은 태블릿 안에만 저장되며 밖으로 나가지 않습니다.",
            ),
            ManualBlock(
                "생일 미리 알림",
                "가족 목록에서 각자에게 생일 미리 알림을 켤 수 있습니다.\n\n" +
                    "켜 두면 생일 3일 전부터 사진 위에 ‘D-3 ○○의 생일’처럼 안내가 나옵니다. " +
                    "당일에는 ‘D-DAY 오늘은 ○○의 생일입니다’로 바뀌고, 생일이 지나면 저절로 사라집니다.\n\n" +
                    "미리 준비할 사람만 켜 두시면 화면이 복잡해지지 않습니다.",
            ),
            ManualBlock(
                "음력 생일",
                "생일이 음력인 분은 음력 생일 칸을 함께 켜 주세요. " +
                    "이때 적어 넣는 날짜는 음력 날짜입니다.\n\n" +
                    "켜면 바로 아래에 ‘올해 양력으로는 ○월 ○일입니다’라고 알려 드립니다. " +
                    "해마다 양력 날짜가 달라지지만 앱이 알아서 다시 계산하므로 고치실 필요가 없습니다.\n\n" +
                    "사진 위 안내에도 이름 뒤에 (음력)이 붙습니다.",
            ),
            ManualBlock(
                "생일 축하 문구",
                "오늘이 등록한 가족의 생일이면 사진 위에 축하 문구가 함께 나옵니다. " +
                    "가족 나이 표시를 켜면 함께 쓸 수 있고, 원하지 않으면 따로 끌 수 있습니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "시간 예약",
        summary = "정해진 시간에 자동으로 켜지고 꺼지게 하는 기능입니다.",
        blocks = listOf(
            ManualBlock(
                "운영 시간",
                "사진과 음악을 각각 몇 시부터 몇 시까지 동작시킬지 정합니다. " +
                    "사진은 하루 종일 두고 음악만 낮에 트는 식으로 따로 정할 수 있습니다.\n\n" +
                    "밤 10시부터 새벽 2시처럼 자정을 넘어가는 시간도 됩니다.",
            ),
            ManualBlock(
                "시간 입력 방법",
                "두 가지 방법이 있습니다.\n\n" +
                    "• 직접 입력 - 06:05 또는 0605처럼 씁니다\n" +
                    "• 버튼 - 30분, 1분 단위로 늘리고 줄입니다\n\n" +
                    "버튼 쪽이 손이 편해서 조금씩 맞출 때 좋습니다.",
            ),
            ManualBlock(
                "요일별 휴식 시간",
                "특정 요일의 특정 시간대만 쉬게 할 수 있습니다. " +
                    "예를 들어 월요일 오전 8시부터 오후 4시까지는 꺼 두는 식입니다.\n\n" +
                    "사진과 음악에 각각 다른 휴식 시간을 줄 수 있습니다.",
            ),
            ManualBlock(
                "부팅 후 자동 시작",
                "이 기능을 켜 두면 태블릿을 껐다 켠 뒤에도 알아서 다시 시작합니다. " +
                    "정전이 있었거나 태블릿을 재시작해도 따로 손대지 않아도 됩니다.\n\n" +
                    "부팅이 끝나고 약 10초 뒤에 그 시각의 시간표를 확인해서 " +
                    "사진과 음악을 각각 켤지 말지 판단합니다.",
            ),
            ManualBlock(
                "수동 재생과 수동 정지",
                "시간표와 상관없이 지금 당장 켜거나 끄고 싶을 때 씁니다. " +
                    "태블릿 홈 화면의 운영 방식 카드와 휴대폰 원격 화면 양쪽에서 쓸 수 있습니다.\n\n" +
                    "중요한 점이 있습니다. 수동 재생과 수동 정지는 **직접 해제하실 때까지 계속 유지됩니다.** " +
                    "이 상태에서는 정해진 시각이 되어도 자동으로 켜지거나 꺼지지 않습니다.\n\n" +
                    "다시 시간표대로 운영하시려면 자동 운영으로 전환을 눌러 주십시오. " +
                    "한 번만 누르시면 그 뒤로는 계속 시간표대로 동작합니다.\n\n" +
                    "지금 어떤 상태인지는 홈 화면의 운영 방식 카드에서 색으로 확인하실 수 있습니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "화면 보호",
        summary = "사람이 없을 때 화면을 어둡게 해 주는 기능입니다.",
        blocks = listOf(
            ManualBlock(
                "어떻게 동작하나요",
                "전면 카메라로 앞에 사람이 있는지만 확인합니다. " +
                    "정해 둔 시간 동안 아무도 없으면 화면을 검게 바꿉니다. " +
                    "다시 사람이 오면 즉시 밝아집니다.\n\n" +
                    "화면만 어두워질 뿐 슬라이드쇼 자체는 계속 돌아가고 있습니다.",
            ),
            ManualBlock(
                "개인정보는 안전한가요",
                "얼굴 영상이나 사진은 저장하지 않습니다. 어디로도 보내지 않습니다. " +
                    "사람이 있는지 없는지만 태블릿 안에서 판단하고 그 결과만 사용합니다. " +
                    "인터넷 연결도 필요 없습니다.",
            ),
            ManualBlock(
                "필요한 권한",
                "카메라 권한이 필요합니다. 설정에서 허용해 주세요. " +
                    "이 기능을 쓰지 않는다면 권한을 주지 않아도 나머지 기능은 모두 정상 동작합니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "무선 전송",
        summary = "휴대폰에서 사진을 보내고 태블릿을 원격으로 조작합니다.",
        blocks = listOf(
            ManualBlock(
                "연결 방법",
                "홈 화면의 Wi-Fi 업로드에서 서버 시작을 누릅니다. " +
                    "QR 코드와 접속 주소, 접속 코드가 나옵니다.\n\n" +
                    "휴대폰은 QR을 찍으면 되고, 컴퓨터는 주소를 입력한 뒤 접속 코드를 넣습니다. " +
                    "휴대폰과 태블릿이 같은 Wi-Fi에 연결되어 있어야 합니다.",
            ),
            ManualBlock(
                "사진 보내기",
                "브라우저 화면에서 큰 선택 버튼을 눌러 사진을 고릅니다. " +
                    "여러 장을 한 번에 보낼 수 있고 폴더 통째로도 됩니다.\n\n" +
                    "파일마다 진행률이 나오고 중간에 멈출 수도 있습니다. " +
                    "이미 있는 것과 똑같은 사진은 자동으로 걸러냅니다.\n\n" +
                    "기본 저장 위치는 DCIM 폴더입니다.",
            ),
            ManualBlock(
                "보유 사진·음악 관리",
                "보유 사진·영상 보기를 누르면 태블릿에 있는 파일을 휴대폰에서 볼 수 있습니다. " +
                    "폴더별로 걸러 보고, 원본을 내려받고, 필요 없는 것을 지울 수 있습니다.\n\n" +
                    "전체 삭제는 실수를 막기 위해 두 번 확인합니다.",
            ),
            ManualBlock(
                "원격 조작",
                "휴대폰에서 슬라이드쇼를 시작하고 멈출 수 있습니다. " +
                    "시간표대로 되돌리거나, 모든 기능을 종료했다가 다시 시작할 수도 있습니다.\n\n" +
                    "모든 기능을 종료해도 원격 연결은 살아 있어서 휴대폰에서 다시 켤 수 있습니다.",
            ),
            ManualBlock(
                "원격 설정",
                "프로그램 옵션 설정을 누르면 태블릿 설정 대부분을 휴대폰에서 바꿀 수 있습니다. " +
                    "저장하면 태블릿에 바로 반영됩니다.\n\n" +
                    "다만 폴더 선택과 안드로이드 권한은 안전을 위해 태블릿에서만 바꿀 수 있습니다.",
            ),
            ManualBlock(
                "접속이 안 될 때",
                "다음을 확인해 보세요.\n\n" +
                    "• 휴대폰의 모바일 데이터를 잠시 끕니다\n" +
                    "• VPN을 사용 중이라면 끕니다\n" +
                    "• 게스트 Wi-Fi가 아니라 태블릿과 같은 Wi-Fi인지 봅니다\n" +
                    "• 화면의 QR을 다시 찍습니다\n\n" +
                    "Wi-Fi 주소가 바뀌면 QR도 자동으로 새로 만들어집니다.",
            ),
        ),
    ),
    ManualChapter(
        tab = "문제 해결",
        summary = "잘 안 될 때 확인할 것과 설정을 지키는 방법입니다.",
        blocks = listOf(
            ManualBlock(
                "정해진 시간에 안 켜져요",
                "설정의 시스템 설정에서 권한을 확인해 주세요. " +
                    "특히 정확한 알람과 배터리 최적화 제외가 허용되어 있어야 합니다.\n\n" +
                    "그리고 운영 방식이 수동 정지로 되어 있지 않은지 확인합니다. " +
                    "설정한 시간표로 작동을 누르면 시간표대로 돌아갑니다.",
            ),
            ManualBlock(
                "사진이 안 보여요",
                "사진 폴더가 등록되어 있는지, 그 폴더에 실제로 사진이 있는지 확인합니다.\n\n" +
                    "즐겨찾기만 보기가 켜져 있는데 즐겨찾기한 사진이 없으면 아무것도 안 나옵니다. " +
                    "숨기기를 너무 많이 했을 때도 마찬가지입니다.\n\n" +
                    "홈 화면에 접근이 필요한 폴더라는 표시가 있으면 그 폴더의 권한을 다시 허용해 주세요.",
            ),
            ManualBlock(
                "영상이 재생되지 않아요",
                "태블릿이 지원하지 않는 형식일 수 있습니다. " +
                    "재생하지 못한 영상은 자동으로 건너뛰고 다음으로 넘어갑니다.\n\n" +
                    "설정의 상태 진단에서 어떤 영상이 문제였는지 확인할 수 있습니다.",
            ),
            ManualBlock(
                "설정 백업",
                "설정 백업·복구에서 지금 설정을 파일로 저장해 둘 수 있습니다. " +
                    "태블릿을 초기화하거나 앱을 다시 설치하기 전에 저장해 두면 " +
                    "나중에 그 파일로 설정을 한 번에 되돌릴 수 있습니다.\n\n" +
                    "사진·영상·음악 파일은 이 백업에 들어가지 않으니 따로 보관하세요.",
            ),
            ManualBlock(
                "오류 보고",
                "문제가 반복되면 상태 진단에서 오류 기록을 이메일로 보낼 수 있습니다. " +
                    "받을 주소는 설정에서 미리 지정해 둡니다.\n\n" +
                    "보고에는 오류 기록과 부팅 기록만 들어갑니다. " +
                    "사진·영상·음악 원본은 절대 포함되지 않습니다.",
            ),
            ManualBlock(
                "개인정보",
                "사진과 영상, 음악은 모두 태블릿 안에서만 처리됩니다. " +
                    "외부 서버로 보내지 않습니다.\n\n" +
                    "무선 업로드와 원격 조작은 사용자가 서버를 켜 둔 동안 " +
                    "같은 Wi-Fi 안에서만 동작합니다.\n\n" +
                    "사람 감지는 얼굴을 저장하거나 전송하지 않고 " +
                    "사람이 있는지 여부만 태블릿 안에서 판단합니다.",
            ),
        ),
    ),
)
