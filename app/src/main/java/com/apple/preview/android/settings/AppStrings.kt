package com.apple.preview.android.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import java.util.Locale

enum class AppLanguage {
    SYSTEM, ZH, EN;

    fun isEnglish(): Boolean = when (this) {
        EN -> true
        ZH -> false
        SYSTEM -> !Locale.getDefault().language.startsWith("zh", ignoreCase = true)
    }
}

data class AppStrings(
    val isEn: Boolean,
    // Brand & Home
    val appName: String,
    val locations: String,
    val documentsGroup: String,
    val recents: String,
    val onDevice: String,
    val folders: String,
    val allDocs: String,
    val openDocumentEllipsis: String,
    val linkFolderEllipsis: String,
    val settingsEllipsis: String,
    val previewSettings: String,
    val lightAppearance: String,
    val darkAppearance: String,
    val switchToLight: String,
    val switchToDark: String,
    val search: String,
    val clear: String,
    val sortRecent: String,
    val sortName: String,
    val sortSize: String,
    val openPdfDoc: String,
    val linkLocalFolder: String,
    val noDocuments: String,
    val noDocumentsHint: String,
    val openPdf: String,
    val linkFolder: String,
    val openItem: String,
    val removeFromRecents: String,
    val colName: String,
    val colKind: String,
    val colPages: String,
    val colSize: String,
    val pdfKind: String,
    val today: String,
    val yesterday: String,
    // Reader Header & Menus
    val backToDocs: String,
    val edited: String,
    val thumbnails: String,
    val toc: String,
    val highlightsAndNotes: String,
    val bookmarks: String,
    val continuousScroll: String,
    val singlePage: String,
    val twoPages: String,
    val addBookmark: String,
    val removeBookmark: String,
    val hideSidebar: String,
    val showSidebar: String,
    val fitToWidth: String,
    val actualSize: String,
    val inspectorAndAppearance: String,
    val rotatePageLeft: String,
    val generalInspector: String,
    val fileName: String,
    val totalPages: String,
    val pageSize: String,
    val pdfVersion: String,
    val author: String,
    val encodingSoftware: String,
    val darkGlassAppearance: String,
    val nightInvertPages: String,
    val print: String,
    val save: String,
    val done: String,
    val cancel: String,
    val goToPage: String,
    val go: String,
    val addTextBox: String,
    val addStickyNote: String,
    val add: String,
    val enterTextHint: String,
    val enterNoteHint: String,
    val createSignature: String,
    val clearCanvas: String,
    val saveSignature: String,
    val signatureNameHint: String,
    val drawSignatureHint: String,
    // Sidebar & Annotations
    val insertBlankAfter: String,
    val insertBlankAtEnd: String,
    val moveUp: String,
    val moveDown: String,
    val deletePage: String,
    val noOutline: String,
    val noPageNotes: String,
    val noBookmarks: String,
    val copy: String,
    val delete: String,
    val highlight: String,
    val underline: String,
    val strikethrough: String,
    val stickyNote: String,
    val textBox: String,
    val annotation: String,
    val inkOrShape: String,
    val newSignature: String,
    val strokeThin: String,
    val strokeMedium: String,
    val strokeBold: String,
    // Settings
    val languageTitle: String,
    val langSystem: String,
    val langZh: String,
    val langEn: String,
    val sidebarHighlightModeTitle: String,
    val modeFocusAware: String,
    val modeFocusAwareDesc: String,
    val modeAlwaysAccent: String,
    val modeAlwaysAccentDesc: String,
    val sidebarHighlightColorTitle: String,
    val colorBlue: String,
    val colorGraphite: String,
    val colorSlateBlue: String,
    val colorPurple: String,
    val colorPink: String,
    val colorOrange: String,
    val colorGreen: String,
    val toastLevelTitle: String,
    val toastEssential: String,
    val toastAll: String,
    val toastOff: String,
    val toastEssentialDesc: String,
    val toastAllDesc: String,
    val toastOffDesc: String
) {
    fun docCount(n: Int): String = if (isEn) {
        if (n == 1) "1 Document" else "$n Documents"
    } else "$n 份文稿"

    fun pageCounter(cur1Based: Int, total: Int): String = if (isEn) {
        "Page $cur1Based of $total"
    } else {
        "页码：$cur1Based/$total"
    }

    fun pagesLabel(n: Int): String = if (isEn) {
        if (n == 1) "1 page" else "$n pages"
    } else "$n 页"

    fun pageNumberLabel(p1Based: Int): String = if (isEn) "Page $p1Based" else "第 $p1Based 页"

    fun enterPageRange(max: Int): String = if (isEn) "Page (1 – $max)" else "输入页码 (1 - $max)"

    fun searchingStatus(query: String, count: Int, active: Boolean): String = if (isEn) {
        if (active) "Searching “$query”… ($count)" else "$count matches for “$query”"
    } else {
        if (active) "正在搜索「$query」… ($count)" else "找到 $count 处「$query」"
    }

    fun fitWidthHud(pct: Int): String = if (isEn) "Fit to Width · $pct%" else "适合宽度 · $pct%"

    fun selectedAnnotLabel(typeName: String, snippet: String): String = if (isEn) {
        if (snippet.isNotBlank()) "$typeName: ${snippet.take(18)}" else "$typeName Selected"
    } else {
        if (snippet.isNotBlank()) "$typeName：${snippet.take(18)}" else "已选中$typeName"
    }

    fun highlightColorName(name: String): String = if (!isEn) name else when (name) {
        "黄色" -> "Yellow"
        "绿色" -> "Green"
        "蓝色" -> "Blue"
        "粉色" -> "Pink"
        "紫色" -> "Purple"
        else -> name
    }

    fun viewModeLabel(name: String): String = when (name) {
        "CONTINUOUS" -> continuousScroll
        "SINGLE" -> singlePage
        "TWO_PAGE" -> twoPages
        else -> continuousScroll
    }

    fun sectionLabel(name: String): String = when (name) {
        "RECENTS" -> recents
        "ON_DEVICE" -> onDevice
        else -> folders
    }

    companion object {
        val ZH = AppStrings(
            isEn = false,
            appName = "预览",
            locations = "位置",
            documentsGroup = "文稿",
            recents = "最近项目",
            onDevice = "此设备",
            folders = "文件夹",
            allDocs = "全部文稿",
            openDocumentEllipsis = "打开文稿",
            linkFolderEllipsis = "关联文件夹",
            settingsEllipsis = "设置",
            previewSettings = "预览设置",
            lightAppearance = "浅色外观",
            darkAppearance = "深色外观",
            switchToLight = "切换浅色外观",
            switchToDark = "切换深色外观",
            search = "搜索",
            clear = "清除",
            sortRecent = "按最近打开排序",
            sortName = "按名称排序",
            sortSize = "按文件大小排序",
            openPdfDoc = "打开 PDF 文稿",
            linkLocalFolder = "关联本地文件夹",
            noDocuments = "暂无文稿",
            noDocumentsHint = "打开 PDF 文稿或关联本地文件夹开始阅读",
            openPdf = "打开 PDF",
            linkFolder = "关联文件夹",
            openItem = "打开文稿",
            removeFromRecents = "从最近项目中移除",
            colName = "名称",
            colKind = "种类",
            colPages = "页数",
            colSize = "大小",
            pdfKind = "PDF 文稿",
            today = "今天",
            yesterday = "昨天",
            backToDocs = "返回文稿列表",
            edited = "已编辑",
            thumbnails = "缩略图",
            toc = "目录",
            highlightsAndNotes = "高亮与笔记",
            bookmarks = "书签",
            continuousScroll = "连续滚动",
            singlePage = "单页",
            twoPages = "双页",
            addBookmark = "添加当前页书签",
            removeBookmark = "移除当前页书签",
            hideSidebar = "隐藏边栏",
            showSidebar = "显示边栏",
            fitToWidth = "适合宽度",
            actualSize = "实际大小 (100%)",
            inspectorAndAppearance = "通用检查器与外观",
            rotatePageLeft = "向左旋转当前页",
            generalInspector = "通用检查器",
            fileName = "文件名",
            totalPages = "总页数",
            pageSize = "当前页尺寸",
            pdfVersion = "PDF 版本",
            author = "作者",
            encodingSoftware = "编码软件",
            darkGlassAppearance = "深色液态玻璃外观",
            nightInvertPages = "夜间护眼反色页面",
            print = "打印",
            save = "保存",
            done = "完成",
            cancel = "取消",
            goToPage = "前往页面",
            go = "前往",
            addTextBox = "添加文本框",
            addStickyNote = "添加备注",
            add = "添加",
            enterTextHint = "输入文字内容",
            enterNoteHint = "输入备注内容",
            createSignature = "创建手写签名",
            clearCanvas = "清除",
            saveSignature = "保存签名",
            signatureNameHint = "签名名称",
            drawSignatureHint = "在此处手写您的签名",
            insertBlankAfter = "在此页后插入空白页",
            insertBlankAtEnd = "在文稿末尾插入空白页",
            moveUp = "上移一页",
            moveDown = "下移一页",
            deletePage = "删除此页",
            noOutline = "本文稿无目录大纲",
            noPageNotes = "当前页暂无高亮或批注",
            noBookmarks = "暂无书签\n点击书签图标添加",
            copy = "拷贝",
            delete = "删除",
            highlight = "高亮",
            underline = "下划线",
            strikethrough = "删除线",
            stickyNote = "备注",
            textBox = "文本框",
            annotation = "标注",
            inkOrShape = "涂鸦/图形",
            newSignature = "新建手写签名",
            strokeThin = "细",
            strokeMedium = "中",
            strokeBold = "粗",
            languageTitle = "语言 / Language",
            langSystem = "跟随系统",
            langZh = "简体中文",
            langEn = "English",
            sidebarHighlightModeTitle = "侧边栏选中高亮方式",
            modeFocusAware = "随焦点切换",
            modeFocusAwareDesc = "点击侧边栏为高亮色，点击正文自动切换为柔和灰蓝",
            modeAlwaysAccent = "始终高亮",
            modeAlwaysAccentDesc = "点击正文时侧边栏也保持高亮色",
            sidebarHighlightColorTitle = "侧边栏高亮颜色",
            colorBlue = "经典蓝",
            colorGraphite = "中性灰",
            colorSlateBlue = "灰蓝",
            colorPurple = "紫色",
            colorPink = "粉色",
            colorOrange = "橙色",
            colorGreen = "绿色",
            toastLevelTitle = "操作轻提示",
            toastEssential = "极简",
            toastAll = "全部",
            toastOff = "关闭",
            toastEssentialDesc = "仅在复制、书签、签名库变更或出错时提示",
            toastAllDesc = "高亮、标记、撤销及页面操作均显示提示",
            toastOffDesc = "隐藏常规操作提示，仅保留错误提醒"
        )

        val EN = AppStrings(
            isEn = true,
            appName = "Preview",
            locations = "Locations",
            documentsGroup = "Documents",
            recents = "Recents",
            onDevice = "On This Device",
            folders = "Folders",
            allDocs = "All Documents",
            openDocumentEllipsis = "Open Document",
            linkFolderEllipsis = "Add Folder",
            settingsEllipsis = "Settings",
            previewSettings = "Preview Settings",
            lightAppearance = "Light Appearance",
            darkAppearance = "Dark Appearance",
            switchToLight = "Light Appearance",
            switchToDark = "Dark Appearance",
            search = "Search",
            clear = "Clear",
            sortRecent = "Sort by Date Opened",
            sortName = "Sort by Name",
            sortSize = "Sort by Size",
            openPdfDoc = "Open PDF Document",
            linkLocalFolder = "Link Local Folder",
            noDocuments = "No Documents",
            noDocumentsHint = "Open a PDF document or link a local folder to start reading",
            openPdf = "Open PDF",
            linkFolder = "Add Folder",
            openItem = "Open",
            removeFromRecents = "Remove from Recents",
            colName = "Name",
            colKind = "Kind",
            colPages = "Pages",
            colSize = "Size",
            pdfKind = "PDF Document",
            today = "Today",
            yesterday = "Yesterday",
            backToDocs = "Back to Documents",
            edited = "Edited",
            thumbnails = "Thumbnails",
            toc = "Table of Contents",
            highlightsAndNotes = "Highlights and Notes",
            bookmarks = "Bookmarks",
            continuousScroll = "Continuous Scroll",
            singlePage = "Single Page",
            twoPages = "Two Pages",
            addBookmark = "Add Bookmark",
            removeBookmark = "Remove Bookmark",
            hideSidebar = "Hide Sidebar",
            showSidebar = "Show Sidebar",
            fitToWidth = "Fit to Width",
            actualSize = "Actual Size (100%)",
            inspectorAndAppearance = "Inspector & Appearance",
            rotatePageLeft = "Rotate Left",
            generalInspector = "General Inspector",
            fileName = "File Name",
            totalPages = "Pages",
            pageSize = "Page Size",
            pdfVersion = "PDF Version",
            author = "Author",
            encodingSoftware = "Encoding Software",
            darkGlassAppearance = "Dark Appearance",
            nightInvertPages = "Invert Page Colors",
            print = "Print",
            save = "Save",
            done = "Done",
            cancel = "Cancel",
            goToPage = "Go to Page",
            go = "Go",
            addTextBox = "Add Text Box",
            addStickyNote = "Add Note",
            add = "Add",
            enterTextHint = "Enter text",
            enterNoteHint = "Enter note",
            createSignature = "Create Signature",
            clearCanvas = "Clear",
            saveSignature = "Save",
            signatureNameHint = "Signature name",
            drawSignatureHint = "Sign here",
            insertBlankAfter = "Insert Blank Page After",
            insertBlankAtEnd = "Insert Blank Page at End",
            moveUp = "Move Up",
            moveDown = "Move Down",
            deletePage = "Delete Page",
            noOutline = "No Table of Contents",
            noPageNotes = "No Highlights or Notes on This Page",
            noBookmarks = "No Bookmarks\nAdd one from the View menu",
            copy = "Copy",
            delete = "Delete",
            highlight = "Highlight",
            underline = "Underline",
            strikethrough = "Strikethrough",
            stickyNote = "Note",
            textBox = "Text",
            annotation = "Annotation",
            inkOrShape = "Markup",
            newSignature = "Create Signature",
            strokeThin = "Thin",
            strokeMedium = "Med",
            strokeBold = "Bold",
            languageTitle = "Language / 语言",
            langSystem = "System",
            langZh = "简体中文",
            langEn = "English",
            sidebarHighlightModeTitle = "Sidebar Selection Style",
            modeFocusAware = "Focus-Aware",
            modeFocusAwareDesc = "Accent color in sidebar; subtle slate gray when reading document",
            modeAlwaysAccent = "Always Accent",
            modeAlwaysAccentDesc = "Keep accent color highlighted when reading document",
            sidebarHighlightColorTitle = "Sidebar Highlight Color",
            colorBlue = "Blue",
            colorGraphite = "Gray",
            colorSlateBlue = "Slate",
            colorPurple = "Purple",
            colorPink = "Pink",
            colorOrange = "Orange",
            colorGreen = "Green",
            toastLevelTitle = "Action Toasts",
            toastEssential = "Minimal",
            toastAll = "All",
            toastOff = "Off",
            toastEssentialDesc = "Only show for Copy, Bookmarks, Signatures, or errors",
            toastAllDesc = "Show toast notifications for all editing and page actions",
            toastOffDesc = "Quiet mode — only show critical error notices"
        )

        fun forLanguage(lang: AppLanguage): AppStrings = if (lang.isEnglish()) EN else ZH
    }
}

val LocalAppStrings = staticCompositionLocalOf { AppStrings.ZH }

@Composable
fun appStrings(): AppStrings = LocalAppStrings.current
