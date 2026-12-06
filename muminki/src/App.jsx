import { createTheme, ThemeProvider } from '@mui/material/styles';

const theme = createTheme({
    typography: {
        fontFamily: 'Times New Roman, sans-serif',
    },
});

import '@fontsource/roboto/300.css'

import './App.css'
import TopBar from './components/TopBar'
import RealMap from './components/RealMap';
import DownBar from './components/DownBar';
import { useState } from 'react';

export const PinStatus = Object.freeze({
    UP: "up",
    PLACED: "placed",
    PICKED: "picked",
});

function App() {
  var [ pinMarkerStatus, setPinMarkerStatus ] = useState(PinStatus.UP);

  return (
    <ThemeProvider theme={theme}>
        <main className='flex flex-col'>
          <TopBar />
          <RealMap 
            className='flex-1'
            pinMarkerStatus={pinMarkerStatus}
          />
          <DownBar
            pinMarkerStatus={pinMarkerStatus}
            setPinMarkerStatus={setPinMarkerStatus}
          />
        </main>
    </ThemeProvider>
  )
}

export default App
