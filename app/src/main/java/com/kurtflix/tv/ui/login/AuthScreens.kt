package com.kurtflix.tv.ui.login

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.kurtflix.tv.KurtflixApp
import com.kurtflix.tv.data.Session
import com.kurtflix.tv.data.UserDto
import com.kurtflix.tv.ui.components.PillButton
import com.kurtflix.tv.ui.components.ProfileImage
import com.kurtflix.tv.ui.theme.K
import com.kurtflix.tv.ui.theme.KText
import com.kurtflix.tv.ui.theme.KType
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Everything before you are signed in:
 * server address → "Who's watching?" → password (only the first time per profile).
 */
@Composable
fun AuthFlow() {
    val store = KurtflixApp.instance.sessions
    var server by remember { mutableStateOf(store.serverUrl) }
    val current = server
    if (current == null) {
        ServerScreen(onConnected = { url ->
            store.serverUrl = url
            server = url
        })
    } else {
        ProfilesScreen(current, onChangeServer = {
            store.serverUrl = null
            server = null
        })
    }
}

private fun normalizeUrl(input: String): String {
    var u = input.trim().trimEnd('/')
    if (!u.startsWith("http://") && !u.startsWith("https://")) u = "http://$u"
    return u
}

@Composable
private fun Brand() {
    KText("KURTFLIX", KType.Display.copy(color = K.Accent, fontSize = 40.sp, letterSpacing = 4.sp))
}

// ------------------------------------------------------------------ server

@Composable
fun ServerScreen(onConnected: (String) -> Unit) {
    val api = KurtflixApp.instance.api
    val scope = rememberCoroutineScope()
    var address by remember { mutableStateOf("http://") }
    var error by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    val fieldRequester = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { fieldRequester.requestFocus() } }

    fun connect() {
        if (busy) return
        busy = true
        error = null
        val url = normalizeUrl(address)
        scope.launch {
            try {
                api.publicInfo(url)
                onConnected(url)
            } catch (e: Exception) {
                error = "Can't reach a Jellyfin server at $url"
            } finally {
                busy = false
            }
        }
    }

    Box(Modifier.fillMaxSize().background(K.Background), contentAlignment = Alignment.Center) {
        Column(Modifier.width(460.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Brand()
            Spacer(Modifier.height(28.dp))
            KText("Connect to your Jellyfin server", KType.Title.copy(fontSize = 22.sp))
            Spacer(Modifier.height(6.dp))
            KText("For example http://192.168.1.20:8096", KType.Small)
            Spacer(Modifier.height(22.dp))
            KField(
                value = address,
                onValueChange = { address = it },
                placeholder = "Server address",
                keyboardType = KeyboardType.Uri,
                imeAction = ImeAction.Go,
                onAction = { connect() },
                requester = fieldRequester,
            )
            Spacer(Modifier.height(18.dp))
            PillButton(if (busy) "Connecting…" else "Connect", onClick = { connect() }, minWidth = 200.dp)
            error?.let {
                Spacer(Modifier.height(14.dp))
                KText(it, KType.Small, color = Color(0xFFFF7A90))
            }
        }
    }
}

// ------------------------------------------------------------------ profiles

@Composable
fun ProfilesScreen(serverUrl: String, onChangeServer: () -> Unit) {
    val app = KurtflixApp.instance
    val scope = rememberCoroutineScope()
    var users by remember { mutableStateOf<List<UserDto>?>(null) }
    var error by remember { mutableStateOf<String?>(null) }
    var askPasswordFor by remember { mutableStateOf<UserDto?>(null) }
    var manual by remember { mutableStateOf(false) }

    LaunchedEffect(serverUrl) {
        try {
            users = app.api.publicUsers(serverUrl)
        } catch (e: Exception) {
            users = emptyList()
            error = "Couldn't load profiles from $serverUrl"
        }
    }

    fun signIn(name: String, password: String, onError: (String) -> Unit) {
        scope.launch {
            try {
                val result = app.api.authenticate(serverUrl, name, password)
                app.sessions.activate(
                    Session(
                        serverUrl = serverUrl,
                        userId = result.user.id,
                        userName = result.user.name,
                        token = result.accessToken,
                        avatarTag = result.user.primaryImageTag,
                        deviceId = app.sessions.deviceIdFor(name),
                    )
                )
            } catch (e: Exception) {
                onError(if ((e as? com.kurtflix.tv.data.ApiException)?.code == 401) "Wrong username or password" else "Sign in failed: ${e.message}")
            }
        }
    }

    // Every profile that signed in on this box, plus the server's public users.
    // (Users hidden from the Jellyfin login screen still show up once they've signed in here.)
    var savedVersion by remember { mutableStateOf(0) }
    val saved = remember(savedVersion) { app.sessions.savedSessions.filter { it.serverUrl == serverUrl } }
    val profiles = remember(users, saved) {
        val public = users.orEmpty()
        saved.map { s -> ProfileEntry(s.userId, public.firstOrNull { it.id == s.userId }?.name ?: s.userName,
                public.firstOrNull { it.id == s.userId }?.primaryImageTag ?: s.avatarTag, s, public.firstOrNull { it.id == s.userId }) } +
            public.filter { u -> saved.none { it.userId == u.id } }.map { ProfileEntry(it.id, it.name, it.primaryImageTag, null, it) }
    }
    var managing by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<Session?>(null) }

    fun pick(p: ProfileEntry) {
        val user = p.user
        when {
            managing -> if (p.saved != null) editing = p.saved.copy(userName = p.name, avatarTag = p.tag)
            p.saved != null -> app.sessions.activate(p.saved.copy(avatarTag = p.tag, userName = p.name))
            user != null && !user.hasPassword -> signIn(user.name, "") { error = it }
            user != null -> askPasswordFor = user
        }
    }

    editing?.let { profile ->
        EditProfileScreen(
            serverUrl = serverUrl,
            profile = profile,
            onSignOut = { app.sessions.forget(profile.userId); savedVersion++; editing = null },
            onDone = { savedVersion++; editing = null },
        )
        return
    }

    val pwUser = askPasswordFor
    if (pwUser != null || manual) {
        PasswordScreen(
            user = pwUser,
            serverUrl = serverUrl,
            onSubmit = { name, pw, onError -> signIn(name, pw, onError) },
            onCancel = { askPasswordFor = null; manual = false },
        )
        return
    }

    // Back: leave manage mode, or go back to the profile you were on.
    val last = saved.firstOrNull { it.userId == app.sessions.lastUserId }
    androidx.activity.compose.BackHandler(enabled = managing || last != null) {
        if (managing) managing = false else last?.let { app.sessions.activate(it) }
    }

    val firstRequester = remember { FocusRequester() }
    val focusIndex = profiles.indexOfFirst { it.id == app.sessions.lastUserId }.coerceAtLeast(0)
    LaunchedEffect(users, managing) { if (users != null) { delay(150); runCatching { firstRequester.requestFocus() } } }

    Box(Modifier.fillMaxSize().background(K.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Brand()
            Spacer(Modifier.height(30.dp))
            KText(if (managing) "Manage Profiles" else "Who's watching?", KType.Title.copy(fontSize = 30.sp))
            if (managing) {
                Spacer(Modifier.height(8.dp))
                KText("Choose a profile to change its picture", KType.Small, color = K.TextDim)
            }
            Spacer(Modifier.height(30.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(26.dp)) {
                profiles.forEachIndexed { i, p ->
                    ProfileTile(
                        name = p.name,
                        modifier = if (i == focusIndex) Modifier.focusRequester(firstRequester) else Modifier,
                        onClick = { pick(p) },
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            ProfileImage(serverUrl, p.id, p.tag, p.name, 110.dp)
                            if (managing) Box(
                                Modifier.size(110.dp).clip(RoundedCornerShape(22.dp)).background(Color(0xB3000000)),
                                contentAlignment = Alignment.Center,
                            ) {
                                if (p.saved != null) Image(Icons.Outlined.Edit, null, Modifier.size(40.dp), colorFilter = ColorFilter.tint(Color.White))
                                else KText("Sign in first", KType.Small)
                            }
                        }
                    }
                }
                if (!managing) ProfileTile(
                    name = "Add Profile",
                    modifier = if (profiles.isEmpty()) Modifier.focusRequester(firstRequester) else Modifier,
                    onClick = { manual = true },
                ) {
                    Box(
                        Modifier.size(110.dp).clip(RoundedCornerShape(22.dp)).background(K.SurfaceHigh),
                        contentAlignment = Alignment.Center,
                    ) {
                        Image(Icons.Outlined.Add, null, Modifier.size(48.dp), colorFilter = ColorFilter.tint(Color.White))
                    }
                }
            }
            Spacer(Modifier.height(36.dp))
            error?.let {
                KText(it, KType.Small, color = Color(0xFFFF7A90))
                Spacer(Modifier.height(12.dp))
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton(if (managing) "Done" else "Manage Profiles", onClick = { managing = !managing })
                if (!managing) PillButton("Change server", onClick = onChangeServer)
            }
            Spacer(Modifier.height(8.dp))
            KText(serverUrl, KType.Small, color = K.TextFaint)
        }
    }
}

// ------------------------------------------------------------------ edit profile

@Composable
private fun EditProfileScreen(serverUrl: String, profile: Session, onSignOut: () -> Unit, onDone: () -> Unit) {
    val app = KurtflixApp.instance
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    var chosen by remember { mutableStateOf(app.sessions.avatarIndex(profile.userId)) }
    var note by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    androidx.activity.compose.BackHandler(onBack = onDone)

    fun choose(index: Int) {
        chosen = index
        app.sessions.setAvatarIndex(profile.userId, index)
        note = "Saving…"
        scope.launch {
            val png = context.resources.openRawResource(com.kurtflix.tv.data.Avatars.ALL[index]).use { it.readBytes() }
            val ok = app.api.uploadAvatar(profile, png)
            note = if (ok) "Saved — other Jellyfin apps will show it too" else "Saved on this TV"
        }
    }

    Box(Modifier.fillMaxSize().background(K.Background), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                key(chosen) { ProfileImage(serverUrl, profile.userId, profile.avatarTag, profile.userName, 84.dp) }
                Spacer(Modifier.width(18.dp))
                Column {
                    KText(profile.userName, KType.Title.copy(fontSize = 28.sp))
                    KText("Choose a profile picture", KType.Small, color = K.TextDim)
                }
            }
            Spacer(Modifier.height(26.dp))
            com.kurtflix.tv.data.Avatars.ALL.chunked(6).forEachIndexed { r, line ->
                Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                    line.forEachIndexed { c, res ->
                        val index = r * 6 + c
                        AvatarChoice(
                            res = res,
                            selected = chosen == index,
                            modifier = if (index == (chosen ?: 0)) Modifier.focusRequester(first) else Modifier,
                            onClick = { choose(index) },
                        )
                    }
                }
                Spacer(Modifier.height(18.dp))
            }
            KText(note ?: " ", KType.Small, color = K.TextDim)
            Spacer(Modifier.height(14.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Done", onClick = onDone, minWidth = 140.dp)
                PillButton("Sign out of this TV", onClick = onSignOut)
            }
        }
    }
}

@Composable
private fun AvatarChoice(res: Int, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    var focused by remember { mutableStateOf(false) }
    Box(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick)
            .scale(if (focused) 1.1f else 1f)
            .border(
                3.dp,
                when { focused -> Color.White; selected -> K.Accent; else -> Color.Transparent },
                RoundedCornerShape(20.dp),
            )
            .padding(4.dp),
    ) {
        Image(
            androidx.compose.ui.res.painterResource(res), null,
            Modifier.size(88.dp).clip(RoundedCornerShape(16.dp)),
            contentScale = androidx.compose.ui.layout.ContentScale.Crop,
        )
    }
}

private data class ProfileEntry(
    val id: String,
    val name: String,
    val tag: String?,
    val saved: Session?,
    val user: UserDto?,
)

@Composable
private fun ProfileTile(
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    image: @Composable () -> Unit,
) {
    var focused by remember { mutableStateOf(false) }
    Column(
        modifier
            .onFocusChanged { focused = it.isFocused }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            Modifier
                .scale(if (focused) 1.08f else 1f)
                .border(if (focused) 3.dp else 0.dp, if (focused) Color.White else Color.Transparent, RoundedCornerShape(22.dp))
                .padding(4.dp)
        ) { image() }
        Spacer(Modifier.height(10.dp))
        KText(name, KType.Button, color = if (focused) Color.White else K.TextDim)
    }
}

// ------------------------------------------------------------------ password

@Composable
private fun PasswordScreen(
    user: UserDto?,
    serverUrl: String,
    onSubmit: (name: String, password: String, onError: (String) -> Unit) -> Unit,
    onCancel: () -> Unit,
) {
    var name by remember { mutableStateOf(user?.name ?: "") }
    var password by remember { mutableStateOf("") }
    var error by remember { mutableStateOf<String?>(null) }
    val first = remember { FocusRequester() }
    LaunchedEffect(Unit) { delay(150); runCatching { first.requestFocus() } }
    androidx.activity.compose.BackHandler(onBack = onCancel)

    Box(Modifier.fillMaxSize().background(K.Background), contentAlignment = Alignment.Center) {
        Column(Modifier.width(420.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            if (user != null) {
                ProfileImage(serverUrl, user.id, user.primaryImageTag, user.name, 96.dp)
                Spacer(Modifier.height(14.dp))
                KText(user.name, KType.Title)
            } else {
                KText("Sign in", KType.Title)
                Spacer(Modifier.height(18.dp))
                KField(name, { name = it }, "Username", requester = first, imeAction = ImeAction.Next)
            }
            Spacer(Modifier.height(14.dp))
            KField(
                value = password,
                onValueChange = { password = it },
                placeholder = "Password",
                password = true,
                imeAction = ImeAction.Done,
                onAction = { onSubmit(name, password) { error = it } },
                requester = if (user != null) first else remember { FocusRequester() },
            )
            Spacer(Modifier.height(18.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PillButton("Sign in", onClick = { onSubmit(name, password) { error = it } }, minWidth = 150.dp)
                PillButton("Back", onClick = onCancel, minWidth = 110.dp)
            }
            error?.let {
                Spacer(Modifier.height(14.dp))
                KText(it, KType.Small, color = Color(0xFFFF7A90))
            }
        }
    }
}

// ------------------------------------------------------------------ text field

@Composable
fun KField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    password: Boolean = false,
    keyboardType: KeyboardType = KeyboardType.Text,
    imeAction: ImeAction = ImeAction.Next,
    onAction: () -> Unit = {},
    requester: FocusRequester = remember { FocusRequester() },
) {
    var focused by remember { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val border by animateColorAsState(if (focused) Color.White else Color(0x33FFFFFF), label = "fieldBorder")
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = KType.Body.copy(color = Color.White, fontWeight = FontWeight.Medium),
        cursorBrush = SolidColor(K.Accent),
        visualTransformation = if (password) PasswordVisualTransformation() else VisualTransformation.None,
        keyboardOptions = KeyboardOptions(
            keyboardType = if (password) KeyboardType.Password else keyboardType,
            imeAction = imeAction,
        ),
        keyboardActions = KeyboardActions(
            onNext = { focusManager.moveFocus(FocusDirection.Down) },
            onDone = { onAction() },
            onGo = { onAction() },
        ),
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(requester)
            .onFocusChanged { focused = it.isFocused },
        decorationBox = { inner ->
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(K.Surface)
                    .border(2.dp, border, RoundedCornerShape(10.dp))
                    .padding(horizontal = 16.dp, vertical = 13.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) KText(placeholder, KType.Body, color = K.TextFaint)
                inner()
            }
        },
    )
}
