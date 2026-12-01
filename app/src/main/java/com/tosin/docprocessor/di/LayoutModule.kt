package com.tosin.docprocessor.di

import android.content.Context
import com.tosin.docprocessor.core.rendering.BitmapImageDimensionsProvider
import com.tosin.docprocessor.domain.pagination.DefaultLayoutEngine
import com.tosin.docprocessor.domain.pagination.ImageDimensionsProvider
import com.tosin.docprocessor.domain.pagination.FlowController
import com.tosin.docprocessor.domain.pagination.ImageLayoutConfig
import com.tosin.docprocessor.domain.pagination.IncrementalPaginator
import com.tosin.docprocessor.domain.pagination.LayoutEngine
import com.tosin.docprocessor.domain.pagination.LayoutRegistry
import com.tosin.docprocessor.domain.pagination.PrintPaginator
import com.tosin.docprocessor.domain.pagination.TextMeasurer
import com.tosin.docprocessor.domain.pagination.UnitConverter
import com.tosin.docprocessor.domain.typography.FontFamilyResolver
import com.tosin.docprocessor.domain.typography.TextFlowResolver
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/** WF-U4: the layout phase is constructed by DI, never by a composable. */
@Module
@InstallIn(SingletonComponent::class)
object LayoutModule {

    @Provides
    @Singleton
    fun provideUnitConverter(@ApplicationContext context: Context): UnitConverter =
        UnitConverter(context)

    @Provides
    @Singleton
    fun provideTextMeasurer(
        @ApplicationContext context: Context,
        unitConverter: UnitConverter,
        fontResolver: FontFamilyResolver,
        flowResolver: TextFlowResolver
    ): TextMeasurer = TextMeasurer(context, unitConverter, fontResolver, flowResolver)

    @Provides
    @Singleton
    fun provideLayoutRegistry(): LayoutRegistry = LayoutRegistry()

    @Provides
    @Singleton
    fun provideFlowController(
        textMeasurer: TextMeasurer,
        unitConverter: UnitConverter
    ): FlowController = FlowController(textMeasurer, unitConverter)

    @Provides
    @Singleton
    fun provideImageDimensionsProvider(@ApplicationContext context: Context): ImageDimensionsProvider =
        BitmapImageDimensionsProvider(context)

    @Provides
    @Singleton
    fun providePrintPaginator(
        textMeasurer: TextMeasurer,
        unitConverter: UnitConverter,
        registry: LayoutRegistry,
        flowController: FlowController,
        imageDimensionsProvider: ImageDimensionsProvider
    ): PrintPaginator = PrintPaginator(
        textMeasurer,
        unitConverter,
        registry,
        flowController,
        imageDimensionsProvider,
        ImageLayoutConfig.Default
    )

    @Provides
    @Singleton
    fun provideIncrementalPaginator(
        printPaginator: PrintPaginator,
        textMeasurer: TextMeasurer,
        unitConverter: UnitConverter,
        registry: LayoutRegistry,
        flowController: FlowController,
        imageDimensionsProvider: ImageDimensionsProvider
    ): IncrementalPaginator = IncrementalPaginator(
        printPaginator,
        textMeasurer,
        unitConverter,
        registry,
        flowController,
        imageDimensionsProvider,
        ImageLayoutConfig.Default
    )

    @Provides
    @Singleton
    fun provideLayoutEngine(
        printPaginator: PrintPaginator,
        incrementalPaginator: IncrementalPaginator
    ): LayoutEngine = DefaultLayoutEngine(printPaginator, incrementalPaginator)
}
