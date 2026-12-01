package com.tosin.docprocessor.di

import android.content.Context
import android.content.SharedPreferences
import com.tosin.docprocessor.core.rendering.DocumentImageLoader
import com.tosin.docprocessor.core.rendering.DocumentImageLoaders
import com.tosin.docprocessor.core.rendering.ImageDecodePolicy
import com.tosin.docprocessor.data.clipboard.AndroidClipboardGateway
import com.tosin.docprocessor.data.clipboard.ClipboardGateway
import com.tosin.docprocessor.data.diagnostics.CrashReportingParseDiagnosticsReporter
import com.tosin.docprocessor.data.diagnostics.CrashReporter
import com.tosin.docprocessor.data.diagnostics.LocalFileCrashReporter
import com.tosin.docprocessor.data.diagnostics.ParseDiagnosticsReporter
import com.tosin.docprocessor.data.draft.DraftRepository
import com.tosin.docprocessor.data.draft.DraftRepositoryImpl
import com.tosin.docprocessor.data.local.DocumentTreePermissionStore
import com.tosin.docprocessor.data.local.DocumentTreePermissionStoreImpl
import com.tosin.docprocessor.data.local.EditorPreferences
import com.tosin.docprocessor.data.local.HomePreferences
import com.tosin.docprocessor.data.local.SharedPrefsThemePreferences
import com.tosin.docprocessor.data.local.ThemePreferences
import com.tosin.docprocessor.data.local.dao.RecentFileDao
import com.tosin.docprocessor.data.local.dao.SharedPrefsRecentFileDao
import com.tosin.docprocessor.data.parser.ParserFactory
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton
import com.tosin.docprocessor.data.repository.DocumentBrowserRepository
import com.tosin.docprocessor.data.repository.DocumentBrowserRepositoryImpl
import com.tosin.docprocessor.data.repository.DocumentRepository
import com.tosin.docprocessor.data.repository.DocumentRepositoryImpl
import com.tosin.docprocessor.data.repository.ThemeRepository
import com.tosin.docprocessor.data.repository.ThemeRepositoryImpl
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.TextFlowResolver
import com.tosin.docprocessor.data.writer.WriterFactory
import com.tosin.docprocessor.data.writer.common.LegacyDocumentExportAdapter
import com.tosin.docprocessor.data.templates.AssetTemplateProvider
import com.tosin.docprocessor.data.templates.TemplateProvider
import com.tosin.docprocessor.ui.editor.EditorAndroidContext
import com.tosin.docprocessor.ui.home.ContentResolverRecentFileMetadataResolver
import com.tosin.docprocessor.ui.home.RecentFileMetadataResolver
import java.io.File

@Module
@InstallIn(SingletonComponent::class)
object AppModule {

    @Provides
    @Singleton
    fun provideDocumentRepository(
        @ApplicationContext context: Context,
        parserFactory: ParserFactory,
        writerFactory: WriterFactory,
        exportAdapter: LegacyDocumentExportAdapter,
        parseDiagnosticsReporter: ParseDiagnosticsReporter,
        crashReporter: CrashReporter
    ): DocumentRepository = DocumentRepositoryImpl(
        context, parserFactory, writerFactory, exportAdapter,
        parseDiagnosticsReporter, crashReporter
    )

    @Provides
    @Singleton
    fun provideDocumentBrowserRepository(
        @ApplicationContext context: Context
    ): DocumentBrowserRepository = DocumentBrowserRepositoryImpl(context)

    @Provides
    @Singleton
    fun provideDocumentTreePermissionStore(
        @ApplicationContext context: Context
    ): DocumentTreePermissionStore = DocumentTreePermissionStoreImpl(context)

    @Provides
    @Singleton
    fun provideTemplateProvider(@ApplicationContext context: Context): TemplateProvider {
        return AssetTemplateProvider(context)
    }

    @Provides
    @Singleton
    fun provideRecentFileDao(@ApplicationContext context: Context): RecentFileDao {
        return SharedPrefsRecentFileDao(context)
    }

    @Provides
    @Singleton
    fun provideThemePreferences(@ApplicationContext context: Context): ThemePreferences {
        return SharedPrefsThemePreferences(context)
    }

    @Provides
    @Singleton
    fun provideHomePreferences(@ApplicationContext context: Context): HomePreferences {
        return HomePreferences(
            context.getSharedPreferences(HomePreferences.PREFS_NAME, Context.MODE_PRIVATE)
        )
    }

    @Provides
    @Singleton
    fun provideThemeRepository(preferences: ThemePreferences): ThemeRepository {
        return ThemeRepositoryImpl(preferences)
    }

    @Provides
    @Singleton
    fun provideDocumentImageLoader(@ApplicationContext context: Context): DocumentImageLoader =
        DocumentImageLoaders.install(
            DocumentImageLoader(
                context = context,
                maxDecodedPixels = ImageDecodePolicy.DEFAULT_MAX_DECODED_PIXELS,
                maxCacheBytes = DocumentImageLoader.DEFAULT_MAX_CACHE_BYTES,
                maxConcurrentDecodes = DocumentImageLoader.DEFAULT_MAX_CONCURRENT_DECODES
            )
        )

    @Provides
    @Singleton
    fun provideFontFamilyResolver(): FontFamilyResolver = FontFamilyResolver()

    @Provides
    @Singleton
    fun provideTextFlowResolver(): TextFlowResolver = TextFlowResolver()

    @Provides
    @Singleton
    fun provideDraftRepository(
        @ApplicationContext context: Context,
        writerFactory: WriterFactory,
        parserFactory: ParserFactory
    ): DraftRepository = DraftRepositoryImpl(context, writerFactory, parserFactory)

    @Provides
    @Singleton
    fun provideClipboardGateway(@ApplicationContext context: Context): ClipboardGateway =
        AndroidClipboardGateway(context)

    @Provides
    @Singleton
    fun provideEditorAndroidContext(@ApplicationContext context: Context): EditorAndroidContext =
        EditorAndroidContext(context)

    @Provides
    @Singleton
    fun provideEditorPreferences(@ApplicationContext context: Context): EditorPreferences {
        return EditorPreferences(
            context.getSharedPreferences(EditorPreferences.PREFS_NAME, Context.MODE_PRIVATE)
        )
    }

    @Provides
    @Singleton
    fun provideRecentFileMetadataResolver(
        @ApplicationContext context: Context
    ): RecentFileMetadataResolver = ContentResolverRecentFileMetadataResolver(context)

    /** Local-only crash/non-fatal sink; app version is supplied on startup. */
    @Provides
    @Singleton
    fun provideCrashReporter(@ApplicationContext context: Context): CrashReporter =
        LocalFileCrashReporter(File(context.filesDir, "diagnostics"))

    @Provides
    @Singleton
    fun provideDiagnosticsPreferences(@ApplicationContext context: Context): SharedPreferences =
        context.getSharedPreferences("diagnostics", Context.MODE_PRIVATE)

    /** WF-U2 → WF-U14: only unrecoverable parse errors become non-fatal reports. */
    @Provides
    @Singleton
    fun provideParseDiagnosticsReporter(
        crashReporter: CrashReporter
    ): ParseDiagnosticsReporter = CrashReportingParseDiagnosticsReporter(crashReporter)
}
