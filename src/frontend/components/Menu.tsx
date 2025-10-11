import {useState, useRef} from 'react';
import {useTheme} from './ThemeProvider';
import {clearCache} from '../utils/cache';

function Menu() {
    const [isOpen, setIsOpen] = useState(false);
    const {theme, toggleTheme} = useTheme();
    const menuRef = useRef<HTMLDivElement>(null);

    const handleToggle = () => {
        setIsOpen(!isOpen);
    };

    const handleClearCache = () => {
        const count = clearCache();
        alert(`Cleared ${count} cached entries`);
        setIsOpen(false);
    };

    const handleThemeToggle = () => {
        toggleTheme();
        setIsOpen(false);
    };

    return (
        <div className="fixed top-2 right-2 z-50">
            <button
                id="menuToggle"
                type="button"
                aria-label="Menu"
                aria-expanded={isOpen}
                onClick={handleToggle}
                className="inline-flex items-center justify-center w-9 h-9 rounded-full border border-slate-300 bg-white text-slate-700 shadow-sm hover:bg-slate-50 dark:border-slate-600 dark:bg-slate-800 dark:text-slate-200 dark:hover:bg-slate-700"
            >
                <svg className="w-5 h-5" stroke="currentColor" viewBox="0 0 24 24">
                    <path strokeLinecap="round" strokeLinejoin="round" strokeWidth="2" d="M4 6h16M4 12h16M4 18h16"/>
                </svg>
            </button>

            {isOpen && (
                <>
                    <div
                        className="fixed inset-0"
                        onClick={() => setIsOpen(false)}
                    />
                    <div
                        ref={menuRef}
                        className="absolute right-0 mt-2 w-48 rounded-lg border border-slate-300 bg-white shadow-lg dark:border-slate-600 dark:bg-slate-800"
                    >
                        <div className="py-1">
                            <button
                                type="button"
                                onClick={handleThemeToggle}
                                className="w-full text-left px-4 py-2 text-sm text-slate-700 hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-slate-700 flex items-center gap-2"
                            >
                                <span>{theme === 'dark' ? '☀️' : '🌙'}</span>
                                <span>Switch to {theme === 'dark' ? 'light' : 'dark'} mode</span>
                            </button>
                            <button
                                type="button"
                                onClick={handleClearCache}
                                className="w-full text-left px-4 py-2 text-sm text-slate-700 hover:bg-slate-50 dark:text-slate-200 dark:hover:bg-slate-700"
                            >
                                Clear Cache
                            </button>
                        </div>
                    </div>
                </>
            )}
        </div>
    );
}

export default Menu;
