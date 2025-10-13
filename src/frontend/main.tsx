import React from 'react';
import ReactDOM from 'react-dom/client';
import App from './App';
import Menu from './components/Menu';
import {ThemeProvider} from './components/ThemeProvider';
import {NetworkGraphProvider} from './components/NetworkGraphProvider';
import './index.css';

ReactDOM.createRoot(document.getElementById('root')!).render(
    <React.StrictMode>
        <ThemeProvider>
            <NetworkGraphProvider>
                <Menu/>
                <App/>
            </NetworkGraphProvider>
        </ThemeProvider>
    </React.StrictMode>,
);
