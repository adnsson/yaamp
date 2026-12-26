package adnsson.musicplayer.ui.components.home

import adnsson.musicplayer.ui.components.feedback.TapLock
import adnsson.musicplayer.R
import adnsson.musicplayer.ui.components.home.ExpressiveSectionHeader
import adnsson.musicplayer.ui.components.home.GreetingBannerCard
import adnsson.musicplayer.ui.theme.Dimens
import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource

@Composable
internal fun HomeGreetingSection(
    isEditMode: Boolean,
    draftEnabled: Boolean,
    onDraftChange: (Boolean) -> Unit,
    visible: Boolean,
    enter: EnterTransition,
    exit: ExitTransition,
    userName: String,
    avatarUri: Uri?,
    bannerArtUri: Uri?,
    hasCustomBanner: Boolean,
    collapseProgress: Float,
    onEditProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        AnimatedVisibility(
            visible = isEditMode,
            enter = enter,
            exit = exit
        ) {
            ExpressiveSectionHeader(
                title = stringResource(R.string.home_section_greeting),
                icon = Icons.Rounded.WavingHand,
                modifier = Modifier.padding(
                    start = Dimens.Space16,
                    end = Dimens.Space16,
                    top = Dimens.Space8,
                    bottom = Dimens.Space6
                ),
                trailingContent = {
                    Switch(
                        checked = draftEnabled,
                        onCheckedChange = onDraftChange
                    )
                }
            )
        }
        AnimatedVisibility(
            visible = visible,
            enter = enter,
            exit = exit
        ) {
            TapLock(locked = isEditMode) {
                GreetingBannerCard(
                    userName = userName.ifBlank { stringResource(R.string.default_user_name) },
                    avatarUri = avatarUri,
                    bannerArtUri = bannerArtUri,
                    hasCustomBanner = hasCustomBanner,
                    collapseProgress = collapseProgress,
                    onEditProfile = onEditProfile,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = Dimens.Space16,
                            end = Dimens.Space16,
                            top = Dimens.Space8,
                            bottom = Dimens.Space4
                        )
                )
            }
        }
    }
}
