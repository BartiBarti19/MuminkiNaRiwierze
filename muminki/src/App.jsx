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

function App() {
  return (
    <ThemeProvider theme={theme}>
        <main className='flex flex-col'>
          <TopBar />
          <RealMap className='flex-1'/>
          <DownBar/>
        </main>
    </ThemeProvider>
  )
}

export default App
