import AddMarkerButton from './AddMarkerButton';
import './DownBar.css'

function DownBar({pinMarkerStatus, setPinMarkerStatus}) {
    var onMarkerClick = () => {
        setPinMarkerStatus(!pinMarkerStatus)
    }

    let active = pinMarkerStatus ? 'active' : ''

    return (
        <div className={`${active} flex flex-col down-bar`}>
            <div className="flex justify-center items-start">
                <AddMarkerButton 
                    pinMarkerStatus={pinMarkerStatus} 
                    onClick={onMarkerClick}
                />
            </div>
            <div className="down-bar-text flex justify-center items-start">Dodaj znacznik</div>
            <div className="down-bar-subtext flex justify-center items-start">Kliknij, aby zaznaczyć miejsce na mapie</div>
            <button className={`${active} add-marker-button`}>dodaj</button>
        </div>
    )
}

export default DownBar;