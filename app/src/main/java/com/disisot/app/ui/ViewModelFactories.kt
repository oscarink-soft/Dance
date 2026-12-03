package com.disisot.app.ui

import androidx.lifecycle.ViewModelProvider.AndroidViewModelFactory.Companion.APPLICATION_KEY
import androidx.lifecycle.viewmodel.CreationExtras
import com.disisot.app.AppContainer
import com.disisot.app.DanceApp

/** Contenedor de dependencias desde las CreationExtras de un ViewModel. */
internal fun CreationExtras.appContainer(): AppContainer =
    (checkNotNull(this[APPLICATION_KEY]) as DanceApp).container
