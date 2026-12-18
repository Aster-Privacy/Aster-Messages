//
// Aster Communications Inc.
//
// Copyright (c) 2026 Aster Communications Inc.
//
// This file is part of this project.
//
// This program is free software: you can redistribute it and/or modify
// it under the terms of the GNU Affero General Public License as published by
// the Free Software Foundation, either version 3 of the License, or
// (at your option) any later version.
//
// This program is distributed in the hope that it will be useful,
// but WITHOUT ANY WARRANTY; without even the implied warranty of
// MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE. See the
// GNU Affero General Public License for more details.
//
// You should have received a copy of the GNU Affero General Public License
// along with this program. If not, see <https://www.gnu.org/licenses/>.
//

package org.astermail.messages

import android.app.Application
import androidx.work.Configuration
import coil.ImageLoader
import coil.ImageLoaderFactory
import org.astermail.messages.account.AccountGraph
import org.astermail.messages.sms.SmsGraph
import org.astermail.messages.sms.SmsGraphProvider
import org.astermail.messages.sms.notify.NotificationChannels
import org.astermail.messages.sms.settings.ThemeBoot
import org.astermail.messages.sms.ui.components.build_sms_image_loader

class AsterMessagesApplication : Application(), SmsGraphProvider, Configuration.Provider, ImageLoaderFactory {

    override val sms_graph: SmsGraph by lazy { SmsGraph(this) }

    override fun newImageLoader(): ImageLoader = build_sms_image_loader(this)

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setMinimumLoggingLevel(android.util.Log.WARN)
            .build()

    override fun onCreate() {
        super.onCreate()
        sync_app_night_mode(this, ThemeBoot.read_mode(this))
        NotificationChannels.ensure(this)
        sms_graph.start()
        AccountGraph.from(this)
    }
}
