import AddMarkerButton from './AddMarkerButton';
import './DownBar.css'

function DownBar() {
    return (
        <div className="flex flex-col down-bar -mt-8">
            <div className="flex justify-center items-start">
                <AddMarkerButton />
            </div>
            <div className="down-bar-text flex justify-center items-start">Dodaj znacznik</div>
            <div className="down-bar-subtext flex justify-center items-start">Kliknij, aby zaznaczyć miejsce na mapie</div>
        </div>
    )
}

export default DownBar;