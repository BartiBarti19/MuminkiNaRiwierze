import { useState } from 'react';
import './EmergencySelector.css'

import blockageImage from '../assets/blokada.png'
import emergencyImage from '../assets/pomoc.png'
import dangerImage from '../assets/zagrozenie.png'

const options = [
    { value: 'Blockage', label: '', image: blockageImage }, 
    { value: 'Danger', label: '', image: dangerImage }, 
    { value: 'Emergency', label: '', image: emergencyImage }
];

function EmergencySelector() {
    const [selected, setSelected] = useState('');
    const [value, setValue] = useState('');

    return (
        <div>
            <div className="
                flex 
                justify-center 
                items-center 
                text-white 
                text-center 
                text-2xl mt-2">
                Wybierz rodzaj
            </div>
            <div className="radio-group">
                {options.map(option => (
                    <button
                        key={option.value}
                        type="button"
                        className={`radio-button ${selected === option.value ? 'selected' : ''}`}
                        onClick={() => setSelected(option.value)}
                        aria-pressed={selected === option.value}
                    >
                        <img className='radio-button-display' src={option.image}/>
                    </button>
                ))}
            </div>
            <div className="
                flex 
                justify-center 
                items-center 
                text-white 
                text-center 
                text-2xl mt-2">
                Dodatkowe informacje:
            </div>
            <input
                type="text"
                value={value}
                onChange={(e) => setValue(e.target.value)}
                placeholder="Wpisz tekst..."
                className="w-full p-3 rounded-lg bg-white text-black outline-none"
            />
        </div>
    );
}

export default EmergencySelector;